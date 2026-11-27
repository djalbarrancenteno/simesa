package com.simesa.backend.service;

import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.repository.SystemConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de SystemConfigService para la carga/descarga del logotipo
 * (§9.3, LOGO-01..LOGO-08 y ampliación H-03 de la Fase 7.1), Mockito puro sin
 * contexto Spring y archivos reales en {@code @TempDir}. Las validaciones siguen
 * el orden §4.3.1 (primera falla gana) y, desde la Fase 7.1 (H-03, M6 §12.3), el
 * formato se valida por magic bytes del contenido (PNG/JPG/WEBP), prevaleciendo
 * el contenido sobre el nombre/extensión del cliente.
 */
@ExtendWith(MockitoExtension.class)
class SystemConfigServiceTest {

    @Mock
    private SystemConfigRepository systemConfigRepository;

    @Mock
    private MultipartFile file;

    @InjectMocks
    private SystemConfigService systemConfigService;

    @TempDir
    Path tempDir;

    private SystemConfig config;

    /** Firma PNG real (magic bytes H-03 §5.2) + carga útil arbitraria. */
    private static final byte[] PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    @BeforeEach
    void setUp() {
        systemConfigService.setUploadsDir(tempDir.toString());
        config = new SystemConfig();
        config.setId(1);
        config.setCompanyName("Restaurante SIMESA");
        config.setCompanyTaxId("J-00000000-0");
        config.setAddress("Dirección principal");
        config.setPhone("0000-0000000");
        config.setExchangeRate(new BigDecimal("36.0000"));
        config.setIvaPercentage(new BigDecimal("16.00"));
        config.setIgtfPercentage(new BigDecimal("3.00"));
    }

    private void stubValidPng() throws Exception {
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(1024L);
        when(file.getBytes()).thenReturn(PNG_BYTES);
    }

    @Test
    @DisplayName("LOGO-01: upload PNG válido guarda uploads/logo.png y fija el logoPath canónico")
    void testLogo01ValidPngUpload() throws Exception {
        stubValidPng();
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));
        when(systemConfigRepository.save(config)).thenReturn(config);

        SystemConfigResponse response = systemConfigService.uploadLogo(file);

        assertNotNull(response);
        assertEquals("/api/system-config/logo", config.getLogoPath());
        assertEquals("SYNCED", config.getSyncStatus());
        Path stored = tempDir.resolve("logo.png");
        assertTrue(Files.exists(stored));
        assertArrayEquals(PNG_BYTES, Files.readAllBytes(stored));
    }

    @Test
    @DisplayName("LOGO-02: upload JPEG borra el logo.png anterior y guarda logo.jpeg")
    void testLogo02ExtensionChange() throws Exception {
        Path previous = tempDir.resolve("logo.png");
        Files.write(previous, new byte[]{9, 9, 9});
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(2048L);
        when(file.getBytes()).thenReturn(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 4, 5, 6});
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));
        when(systemConfigRepository.save(config)).thenReturn(config);

        systemConfigService.uploadLogo(file);

        assertFalse(Files.exists(previous));
        assertTrue(Files.exists(tempDir.resolve("logo.jpeg")));
        assertFalse(Files.exists(tempDir.resolve("logo.png")));
    }

    @Test
    @DisplayName("LOGO-03: sin archivo o con archivo vacío responde 400")
    void testLogo03MissingFile() {
        // Primera falla (§4.3.1 orden 1): part ausente.
        ApiException nullFile = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(null));
        assertEquals(HttpStatus.BAD_REQUEST, nullFile.getStatus());
        assertEquals("El archivo del logotipo es obligatorio", nullFile.getMessage());

        // Part presente pero vacía.
        when(file.isEmpty()).thenReturn(true);
        ApiException blankFile = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
        assertEquals("El archivo del logotipo es obligatorio", blankFile.getMessage());
    }

    @Test
    @DisplayName("LOGO-04: contenido que no es PNG/JPG/WEBP (gif/svg/html) responde 400 (H-03)")
    void testLogo04InvalidContent() throws Exception {
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(1024L);
        // Bytes reales de un GIF y texto plano para svg/html: ningún magic byte válido.
        when(file.getBytes()).thenReturn(
                new byte[]{'G', 'I', 'F', '8', '9', 'a', 0, 0, 0, 0, 0, 0},
                "<svg xmlns=\"http://www.w3.org/2000/svg\">".getBytes(StandardCharsets.UTF_8),
                "<!DOCTYPE html><html>".getBytes(StandardCharsets.UTF_8));
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));

        for (String expected : new String[]{
                "El archivo debe ser una imagen PNG, JPG o WEBP válida",
                "El archivo debe ser una imagen PNG, JPG o WEBP válida",
                "El archivo debe ser una imagen PNG, JPG o WEBP válida"}) {
            ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals(expected, ex.getMessage());
        }
        assertTrue(Files.list(tempDir).count() == 0);
    }

    @Test
    @DisplayName("LOGO-05: archivo mayor a 2 MiB responde 400")
    void testLogo05OversizedFile() {
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(2L * 1024 * 1024 + 1);

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El logotipo no puede exceder 2 MB", ex.getMessage());
    }

    @Test
    @DisplayName("LOGO-06: GET sin logo configurado responde 404")
    void testLogo06GetWithoutLogo() {
        config.setLogoPath(null);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.getLogo());
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("El logotipo no está configurado", ex.getMessage());
    }

    @Test
    @DisplayName("LOGO-07: GET con logo.png devuelve los bytes con image/png")
    void testLogo07GetPng() throws Exception {
        config.setLogoPath("/api/system-config/logo");
        byte[] bytes = "PNG-TEST-Á".getBytes(StandardCharsets.UTF_8);
        Files.write(tempDir.resolve("logo.png"), bytes);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));

        SystemConfigService.LogoFile logo = systemConfigService.getLogo();
        assertArrayEquals(bytes, logo.content());
        assertEquals("image/png", logo.contentType());
    }

    @Test
    @DisplayName("LOGO-07b: GET con logo.jpeg devuelve los bytes con image/jpeg")
    void testLogo07bGetJpeg() throws Exception {
        config.setLogoPath("/api/system-config/logo");
        byte[] bytes = new byte[]{10, 20, 30};
        Files.write(tempDir.resolve("logo.jpeg"), bytes);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));

        SystemConfigService.LogoFile logo = systemConfigService.getLogo();
        assertArrayEquals(bytes, logo.content());
        assertEquals("image/jpeg", logo.contentType());
    }

    @Test
    @DisplayName("LOGO-08: upload con la fila 1 ausente responde 404 y no escribe archivos")
    void testLogo08MissingConfigRow() throws Exception {
        // La validación de la fila 1 (§4.3.1) ocurre ANTES de leer el contenido y
        // escribir el archivo: no se stubbea getBytes() porque nunca se consume.
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(1024L);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Configuración del sistema no encontrada", ex.getMessage());
        assertTrue(Files.list(tempDir).count() == 0);
    }

    // ------------------------------------------------------------------
    // H-03 (Fase 7.1 §5.2, cierra M6 §12.3): magic bytes y WEBP
    // ------------------------------------------------------------------

    @Test
    @DisplayName("LOGO-09: upload WEBP (RIFF+WEBP offset 8) guarda logo.webp y GET sirve image/webp")
    void testLogo09WebpUploadAndDownload() throws Exception {
        byte[] webp = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn((long) webp.length);
        when(file.getBytes()).thenReturn(webp);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));
        when(systemConfigRepository.save(config)).thenReturn(config);

        systemConfigService.uploadLogo(file);

        assertTrue(Files.exists(tempDir.resolve("logo.webp")));
        assertEquals("/api/system-config/logo", config.getLogoPath());

        config.setLogoPath("/api/system-config/logo");
        SystemConfigService.LogoFile logo = systemConfigService.getLogo();
        assertArrayEquals(webp, logo.content());
        assertEquals("image/webp", logo.contentType());
    }

    @Test
    @DisplayName("LOGO-10: la extensión física almacenada se deriva de los magic bytes del contenido")
    void testLogo10ContentPrevailsOverFilename() throws Exception {
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn((long) PNG_BYTES.length);
        when(file.getBytes()).thenReturn(PNG_BYTES);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));
        when(systemConfigRepository.save(config)).thenReturn(config);

        systemConfigService.uploadLogo(file);

        // El nombre del cliente no se consulta: el formato detectado decide la extensión.
        assertTrue(Files.exists(tempDir.resolve("logo.png")));
        assertFalse(Files.exists(tempDir.resolve("logo.jpg")));
    }

    @Test
    @DisplayName("LOGO-11: contenido truncado sin magic bytes reconocibles responde 400")
    void testLogo11UndetectableContent() throws Exception {
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(12L);
        when(file.getBytes()).thenReturn(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12});
        when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El archivo debe ser una imagen PNG, JPG o WEBP válida", ex.getMessage());
        assertTrue(Files.list(tempDir).count() == 0);
    }
}
