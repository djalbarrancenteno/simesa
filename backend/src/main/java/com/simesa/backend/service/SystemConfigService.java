package com.simesa.backend.service;

import com.simesa.backend.dto.SystemConfigRequest;
import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.repository.SystemConfigRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Configuración del sistema: fila única de parámetros globales (RF-30, RF-31,
 * {@code MODULO5_BACKEND_SPEC.md §4.7}) y carga/descarga del logotipo institucional
 * (RF-30, CH-M06-01; {@code MODULO6_BACKEND_SPEC.md §4.3}).
 * <p>
 * Lectura para todo rol autenticado (tasa y alícuotas para mostrar montos) y
 * actualización exclusiva del Administrador SIEMPRE sobre la fila {@code id = 1}
 * (creada por el seeder §8.1; no se crea ni se borra, 404 si falta). Los cambios
 * aplican de forma inmediata en los cobros subsiguientes: los cobros posteriores
 * leen la tasa/alícuotas vigentes; las facturas emitidas no se recalculan (RN-07).
 * <p>
 * Logotipo (M6): el archivo se guarda como {@code logo.<ext>} (nombre fijo generado
 * por el servidor, nunca el del cliente: evita path traversal), límite 2 MiB, y
 * {@code logoPath} se fija a la URL canónica {@code /api/system-config/logo}
 * (§11.5 del spec M6).
 * <p>
 * (H-03, Fase 7.1 §5.2 — cierra M6 §12.3) El formato se valida por <b>magic bytes</b>
 * del contenido — PNG {@code 89 50 4E 47 0D 0A 1A 0A}, JPEG {@code FF D8 FF} y WEBP
 * {@code RIFF…WEBP} en offset 8 — y prevalece sobre el nombre/extensión del cliente:
 * la extensión física del archivo almacenado y el Content-Type servido por {@code GET}
 * se derivan SIEMPRE del formato detectado. La lista blanca se amplía de PNG/JPG a
 * PNG/JPG/WEBP (ratificado por el usuario 27-11-2026).
 */
@Service
public class SystemConfigService {

    /** URL canónica del logotipo que se persiste en {@code logo_path} (§11.5). */
    private static final String CANONICAL_LOGO_PATH = "/api/system-config/logo";

    /** Límite del logotipo: 2 MiB = 2.097.152 bytes (§4.3.1). */
    private static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;

    /** Formatos de imagen aceptados por magic bytes (H-03): png, jpeg, webp. */
    private static final Set<String> DETECTED_FORMATS = Set.of("png", "jpeg", "webp");

    /** Content-Type servido por {@code GET} para cada formato detectado (H-03, §5.2). */
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png",
            "jpeg", "image/jpeg",
            "webp", "image/webp");

    /**
     * Extensiones buscadas al descargar (orden de resolución). Incluye {@code jpg}
     * por compatibilidad con logotipos almacenados por la versión M6 original.
     */
    private static final List<String> LOGO_EXTENSIONS = List.of("png", "jpeg", "webp", "jpg");

    private final SystemConfigRepository systemConfigRepository;

    /** Directorio local de subidas (patrón {@code backup.dir}; propiedad §2.3). */
    private String uploadsDir;

    public SystemConfigService(SystemConfigRepository systemConfigRepository) {
        this.systemConfigRepository = systemConfigRepository;
    }

    /** Inyección de la propiedad {@code simesa.uploads.dir}; expuesta para pruebas unitarias. */
    @Value("${simesa.uploads.dir:uploads}")
    void setUploadsDir(String uploadsDir) {
        this.uploadsDir = uploadsDir;
    }

    /** Contenido descargable del logotipo: bytes crudos y Content-Type de imagen. */
    public record LogoFile(byte[] content, String contentType) {
    }

    /** Lee la fila única {@code id = 1} (404 si el seeder no corrió). */
    @Transactional(readOnly = true)
    public SystemConfigResponse getSystemConfig() {
        return SystemConfigResponse.from(requireConfig());
    }

    /** Actualiza SIEMPRE la fila única {@code id = 1} (no crea ni borra; 404 si falta). */
    @Transactional
    public SystemConfigResponse updateSystemConfig(SystemConfigRequest request) {
        SystemConfig config = requireConfig();
        config.setCompanyName(request.companyName());
        config.setCompanyTaxId(request.companyTaxId());
        config.setAddress(request.address());
        config.setPhone(request.phone());
        config.setLogoPath(request.logoPath());
        config.setExchangeRate(request.exchangeRate());
        config.setIvaPercentage(request.ivaPercentage());
        config.setIgtfPercentage(request.igtfPercentage());
        config.setSyncStatus("SYNCED");
        return SystemConfigResponse.from(systemConfigRepository.save(config));
    }

    /**
     * Carga del logotipo (RF-30, §4.3.1; H-03 Fase 7.1 §5.2): validaciones en orden
     * (primera falla gana) — archivo presente, tamaño ≤ 2 MiB, fila 1 existente,
     * magic bytes PNG/JPEG/WEBP (el contenido manda sobre el nombre/extensión) —;
     * guarda {@code logo.<ext-detected>} en {@code simesa.uploads.dir} (sobrescribe y
     * elimina el anterior si cambió de extensión) y fija el {@code logoPath} canónico.
     */
    @Transactional
    public SystemConfigResponse uploadLogo(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("El archivo del logotipo es obligatorio");
        }
        if (file.getSize() > MAX_LOGO_BYTES) {
            throw ApiException.badRequest("El logotipo no puede exceder 2 MB");
        }
        SystemConfig config = requireConfig();
        byte[] content = readLogoBytes(file);
        // (H-03) Validación por contenido: un archivo renombrado con otra extensión se
        // acepta o rechaza según sus magic bytes, nunca según el nombre del cliente.
        String format = detectImageFormat(content);
        if (format == null || !DETECTED_FORMATS.contains(format)) {
            throw ApiException.badRequest("El archivo debe ser una imagen PNG, JPG o WEBP válida");
        }
        storeLogoFile(content, format);
        config.setLogoPath(CANONICAL_LOGO_PATH);
        config.setSyncStatus("SYNCED");
        return SystemConfigResponse.from(systemConfigRepository.save(config));
    }

    /**
     * Descarga del logotipo (RF-30, §4.3.2): bytes crudos con Content-Type derivado
     * de los magic bytes del contenido (H-03: prevalece el contenido sobre la
     * extensión; fallback a la extensión física del archivo para logos legacy);
     * 404 "El logotipo no está configurado" si {@code logoPath} es nulo o el
     * archivo no existe.
     */
    @Transactional(readOnly = true)
    public LogoFile getLogo() {
        SystemConfig config = requireConfig();
        if (config.getLogoPath() == null || config.getLogoPath().isBlank()) {
            throw ApiException.notFound("El logotipo no está configurado");
        }
        Path stored = findStoredLogo();
        if (stored == null) {
            throw ApiException.notFound("El logotipo no está configurado");
        }
        byte[] content;
        try {
            content = Files.readAllBytes(stored);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo leer el logotipo");
        }
        // (H-03) El Content-Type se resuelve por contenido; si los bytes no corresponden
        // a un formato conocido (p. ej. un logo legacy escrito por la versión M6), se
        // conserva el mapeo por extensión física del archivo almacenado.
        String format = detectImageFormat(content);
        String contentType = format != null ? CONTENT_TYPES.get(format) : contentTypeByExtension(stored);
        return new LogoFile(content, contentType);
    }

    // -------------------------------------------------------------------------
    // Ayudantes del logotipo (§4.3 / H-03)
    // -------------------------------------------------------------------------

    /** Lee los bytes del multipart (500 uniforme ante fallo de E/S). */
    private byte[] readLogoBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el logotipo", e);
        }
    }

    /**
     * Detecta el formato real del contenido por magic bytes (H-03, §5.2):
     * PNG {@code 89 50 4E 47 0D 0A 1A 0A}; JPEG {@code FF D8 FF}; WEBP {@code "RIFF"}
     * + {@code "WEBP"} en offset 8. Devuelve {@code png}, {@code jpeg}, {@code webp}
     * o {@code null} si el contenido no corresponde a un formato aceptado.
     */
    String detectImageFormat(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return "png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    /** Content-Type por extensión física del archivo almacenado (fallback legacy). */
    private String contentTypeByExtension(Path stored) {
        String name = stored.getFileName().toString();
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    /** Escribe {@code logo.<formato-detectado>} y elimina el logo anterior con otra extensión. */
    private void storeLogoFile(byte[] content, String format) {
        try {
            Path uploads = Path.of(uploadsDir);
            Files.createDirectories(uploads);
            String targetName = "logo." + format;
            try (DirectoryStream<Path> existing = Files.newDirectoryStream(uploads, "logo.*")) {
                for (Path previous : existing) {
                    if (!previous.getFileName().toString().equals(targetName)) {
                        Files.deleteIfExists(previous);
                    }
                }
            }
            Files.write(uploads.resolve(targetName), content);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el logotipo", e);
        }
    }

    /** Localiza el logotipo almacenado ({@code logo.png}/{@code logo.jpeg}/{@code logo.webp}/{@code logo.jpg}). */
    private Path findStoredLogo() {
        for (String extension : LOGO_EXTENSIONS) {
            Path candidate = Path.of(uploadsDir, "logo." + extension);
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private SystemConfig requireConfig() {
        return systemConfigRepository.findById(1)
                .orElseThrow(() -> ApiException.notFound("Configuración del sistema no encontrada"));
    }
}