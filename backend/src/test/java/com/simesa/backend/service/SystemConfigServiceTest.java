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
 * (§9.3, LOGO-01..LOGO-08), Mockito puro sin contexto Spring y archivos reales en
 * {@code @TempDir}. Las validaciones siguen el orden §4.3.1 (primera falla gana).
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
        when(file.getOriginalFilename()).thenReturn("marca.png");
        when(file.getSize()).thenReturn(1024L);
        when(file.getBytes()).thenReturn(new byte[]{1, 2, 3});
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
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(stored));
    }

    @Test
    @DisplayName("LOGO-02: upload JPEG borra el logo.png anterior y guarda logo.jpeg")
    void testLogo02ExtensionChange() throws Exception {
        Path previous = tempDir.resolve("logo.png");
        Files.write(previous, new byte[]{9, 9, 9});
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("nueva-marca.JPEG");
        when(file.getSize()).thenReturn(2048L);
        when(file.getBytes()).thenReturn(new byte[]{4, 5, 6});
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
    @DisplayName("LOGO-04: extensión inválida (gif/svg/html) responde 400 con el literal")
    void testLogo04InvalidExtension() {
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("logo.gif", "logo.svg", "logo.html");

        for (String expected : new String[]{"El logotipo debe ser un archivo PNG o JPG",
                "El logotipo debe ser un archivo PNG o JPG", "El logotipo debe ser un archivo PNG o JPG"}) {
            ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals(expected, ex.getMessage());
        }
    }

    @Test
    @DisplayName("LOGO-05: archivo mayor a 2 MiB responde 400")
    void testLogo05OversizedFile() {
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("logo.png");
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
        // La validación de la fila 1 (orden 4, §4.3.1) ocurre ANTES de escribir el archivo:
        // no se stubbea getBytes() porque nunca se consume (Mockito estricto).
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("marca.png");
        when(file.getSize()).thenReturn(1024L);
        when(systemConfigRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigService.uploadLogo(file));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Configuración del sistema no encontrada", ex.getMessage());
        assertTrue(Files.list(tempDir).count() == 0);
    }
}