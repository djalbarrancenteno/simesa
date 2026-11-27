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
 * por el servidor, nunca el del cliente: evita path traversal), lista blanca de
 * extensiones PNG/JPG, límite 2 MiB, y {@code logoPath} se fija a la URL canónica
 * {@code /api/system-config/logo} (§11.5 del spec M6).
 */
@Service
public class SystemConfigService {

    /** URL canónica del logotipo que se persiste en {@code logo_path} (§11.5). */
    private static final String CANONICAL_LOGO_PATH = "/api/system-config/logo";

    /** Límite del logotipo: 2 MiB = 2.097.152 bytes (§4.3.1). */
    private static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;

    /** Extensiones permitidas (case-insensitive), §4.3.1. */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg");

    /** Extensiones buscadas al descargar (orden de resolución). */
    private static final List<String> LOGO_EXTENSIONS = List.of("png", "jpeg", "jpg");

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
     * Carga del logotipo (RF-30, §4.3.1): validaciones en orden (primera falla gana) —
     * archivo presente, extensión en lista blanca, tamaño ≤ 2 MiB, fila 1 existente —;
     * guarda {@code logo.<ext>} en {@code simesa.uploads.dir} (sobrescribe y elimina el
     * anterior si cambió de extensión) y fija el {@code logoPath} canónico.
     */
    @Transactional
    public SystemConfigResponse uploadLogo(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("El archivo del logotipo es obligatorio");
        }
        String extension = extractExtension(file.getOriginalFilename());
        if (extension == null || !ALLOWED_EXTENSIONS.contains(extension)) {
            throw ApiException.badRequest("El logotipo debe ser un archivo PNG o JPG");
        }
        if (file.getSize() > MAX_LOGO_BYTES) {
            throw ApiException.badRequest("El logotipo no puede exceder 2 MB");
        }
        SystemConfig config = requireConfig();
        storeLogoFile(file, extension);
        config.setLogoPath(CANONICAL_LOGO_PATH);
        config.setSyncStatus("SYNCED");
        return SystemConfigResponse.from(systemConfigRepository.save(config));
    }

    /**
     * Descarga del logotipo (RF-30, §4.3.2): bytes crudos con Content-Type según la
     * extensión física del archivo; 404 "El logotipo no está configurado" si
     * {@code logoPath} es nulo o el archivo no existe.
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
        String contentType = stored.getFileName().toString().endsWith(".png")
                ? "image/png"
                : "image/jpeg";
        try {
            return new LogoFile(Files.readAllBytes(stored), contentType);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo leer el logotipo");
        }
    }

    // -------------------------------------------------------------------------
    // Ayudantes del logotipo (§4.3)
    // -------------------------------------------------------------------------

    /** Escribe {@code logo.<ext>} y elimina el logo anterior con otra extensión. */
    private void storeLogoFile(MultipartFile file, String extension) {
        try {
            Path uploads = Path.of(uploadsDir);
            Files.createDirectories(uploads);
            String targetName = "logo." + extension;
            try (DirectoryStream<Path> existing = Files.newDirectoryStream(uploads, "logo.*")) {
                for (Path previous : existing) {
                    if (!previous.getFileName().toString().equals(targetName)) {
                        Files.deleteIfExists(previous);
                    }
                }
            }
            Files.write(uploads.resolve(targetName), file.getBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el logotipo", e);
        }
    }

    /** Localiza el logotipo almacenado ({@code logo.png}/{@code logo.jpeg}/{@code logo.jpg}). */
    private Path findStoredLogo() {
        for (String extension : LOGO_EXTENSIONS) {
            Path candidate = Path.of(uploadsDir, "logo." + extension);
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** Extensión del nombre original, en minúsculas; {@code null} si no tiene. */
    private String extractExtension(String originalFilename) {
        if (originalFilename == null) {
            return null;
        }
        int dot = originalFilename.lastIndexOf('.');
        if (dot < 0 || dot == originalFilename.length() - 1) {
            return null;
        }
        return originalFilename.substring(dot + 1).toLowerCase();
    }

    private SystemConfig requireConfig() {
        return systemConfigRepository.findById(1)
                .orElseThrow(() -> ApiException.notFound("Configuración del sistema no encontrada"));
    }
}