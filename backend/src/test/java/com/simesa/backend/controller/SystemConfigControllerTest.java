package com.simesa.backend.controller;

import com.simesa.backend.dto.SystemConfigRequest;
import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.SystemConfigService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para SystemConfigController (§9.4), sin MockMvc: 200 GET/PUT,
 * 404 sin fila y literales 400 de §4.7.2 (validación del DTO sin contexto Spring).
 */
@ExtendWith(MockitoExtension.class)
class SystemConfigControllerTest {

    @Mock
    private SystemConfigService systemConfigService;

    @InjectMocks
    private SystemConfigController systemConfigController;

    private SystemConfigResponse sampleResponse() {
        return new SystemConfigResponse("Restaurante SIMESA", "J-00000000-0",
                "Dirección principal del establecimiento", "0000-0000000", null,
                new BigDecimal("36.0000"), new BigDecimal("16.00"), new BigDecimal("3.00"), null);
    }

    private SystemConfigRequest sampleRequest() {
        return new SystemConfigRequest("Restaurante SIMESA", "J-00000000-0",
                "Dirección principal del establecimiento", "0000-0000000", null,
                new BigDecimal("36.0000"), new BigDecimal("16.00"), new BigDecimal("3.00"));
    }

    @Test
    @DisplayName("GET delega en el servicio y responde el shape §4.7.1")
    void testGetSystemConfig() {
        when(systemConfigService.getSystemConfig()).thenReturn(sampleResponse());

        SystemConfigResponse response = systemConfigController.getSystemConfig();

        assertEquals("Restaurante SIMESA", response.companyName());
        assertEquals(0, new BigDecimal("36.0000").compareTo(response.exchangeRate()));
        verify(systemConfigService).getSystemConfig();
    }

    @Test
    @DisplayName("GET sin fila sembrada propaga 404")
    void testGetSystemConfigNotFound() {
        when(systemConfigService.getSystemConfig())
                .thenThrow(ApiException.notFound("Configuración del sistema no encontrada"));

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigController.getSystemConfig());

        assertEquals("Configuración del sistema no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("PUT delega la actualización sobre la fila única")
    void testPutSystemConfig() {
        when(systemConfigService.updateSystemConfig(sampleRequest())).thenReturn(sampleResponse());

        SystemConfigResponse response = systemConfigController.updateSystemConfig(sampleRequest());

        assertEquals(0, new BigDecimal("3.00").compareTo(response.igtfPercentage()));
        verify(systemConfigService).updateSystemConfig(sampleRequest());
    }

    @Test
    @DisplayName("PUT sin fila sembrada propaga 404")
    void testPutSystemConfigNotFound() {
        when(systemConfigService.updateSystemConfig(sampleRequest()))
                .thenThrow(ApiException.notFound("Configuración del sistema no encontrada"));

        ApiException ex = assertThrows(ApiException.class,
                () -> systemConfigController.updateSystemConfig(sampleRequest()));

        assertEquals("Configuración del sistema no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("Literales 400 de §4.7.2 validados directamente sobre el DTO (sin MockMvc)")
    void testSystemConfigRequestValidationLiterals() {
        jakarta.validation.Validator validator = jakarta.validation.Validation
                .buildDefaultValidatorFactory().getValidator();

        SystemConfigRequest noCompany = new SystemConfigRequest(" ", "J-00000000-0",
                "Dirección", "0000", null, new BigDecimal("36.0000"),
                new BigDecimal("16.00"), new BigDecimal("3.00"));
        Set<jakarta.validation.ConstraintViolation<SystemConfigRequest>> v1 = validator.validate(noCompany);
        assertEquals(1, v1.size());
        assertEquals("El nombre de la empresa es obligatorio", v1.iterator().next().getMessage());

        SystemConfigRequest noRif = new SystemConfigRequest("Empresa", " ",
                "Dirección", "0000", null, new BigDecimal("36.0000"),
                new BigDecimal("16.00"), new BigDecimal("3.00"));
        assertEquals("El RIF de la empresa es obligatorio",
                validator.validate(noRif).iterator().next().getMessage());

        SystemConfigRequest noAddress = new SystemConfigRequest("Empresa", "J-0",
                " ", "0000", null, new BigDecimal("36.0000"),
                new BigDecimal("16.00"), new BigDecimal("3.00"));
        assertEquals("La dirección es obligatoria",
                validator.validate(noAddress).iterator().next().getMessage());

        SystemConfigRequest noPhone = new SystemConfigRequest("Empresa", "J-0",
                "Dirección", " ", null, new BigDecimal("36.0000"),
                new BigDecimal("16.00"), new BigDecimal("3.00"));
        assertEquals("El teléfono es obligatorio",
                validator.validate(noPhone).iterator().next().getMessage());

        SystemConfigRequest zeroRate = new SystemConfigRequest("Empresa", "J-0",
                "Dirección", "0000", null, BigDecimal.ZERO,
                new BigDecimal("16.00"), new BigDecimal("3.00"));
        assertEquals("La tasa de cambio debe ser mayor que cero",
                validator.validate(zeroRate).iterator().next().getMessage());

        SystemConfigRequest negativeIva = new SystemConfigRequest("Empresa", "J-0",
                "Dirección", "0000", null, new BigDecimal("36.0000"),
                new BigDecimal("-1.00"), new BigDecimal("3.00"));
        assertEquals("El porcentaje de IVA no puede ser negativo",
                validator.validate(negativeIva).iterator().next().getMessage());

        SystemConfigRequest negativeIgtf = new SystemConfigRequest("Empresa", "J-0",
                "Dirección", "0000", null, new BigDecimal("36.0000"),
                new BigDecimal("16.00"), new BigDecimal("-1.00"));
        assertEquals("El porcentaje de IGTF no puede ser negativo",
                validator.validate(negativeIgtf).iterator().next().getMessage());
    }
    // ------------------------------------------------------------------
    // M6 (RF-30, §9.4): delegación multipart del logotipo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("POST /logo delega el multipart en el servicio (solo admin)")
    void testUploadLogoDelegates() {
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(systemConfigService.uploadLogo(file)).thenReturn(sampleResponse());

        SystemConfigResponse response = systemConfigController.uploadLogo(file);

        assertEquals("Restaurante SIMESA", response.companyName());
        verify(systemConfigService).uploadLogo(file);
    }

    @Test
    @DisplayName("POST /logo propaga el 400 con el literal de validación")
    void testUploadLogoPropagates400() {
        MultipartFile file = org.mockito.Mockito.mock(MultipartFile.class);
        when(systemConfigService.uploadLogo(file))
                .thenThrow(ApiException.badRequest("El logotipo debe ser un archivo PNG o JPG"));

        ApiException ex = assertThrows(ApiException.class, () -> systemConfigController.uploadLogo(file));

        assertEquals(400, ex.getStatus().value());
        assertEquals("El logotipo debe ser un archivo PNG o JPG", ex.getMessage());
    }

    @Test
    @DisplayName("GET /logo devuelve los bytes crudos con Content-Type de imagen")
    void testGetLogoReturnsBytes() {
        when(systemConfigService.getLogo())
                .thenReturn(new SystemConfigService.LogoFile(new byte[]{1, 2, 3}, "image/png"));

        ResponseEntity<byte[]> entity = systemConfigController.getLogo();

        assertEquals(200, entity.getStatusCode().value());
        assertEquals(MediaType.IMAGE_PNG, entity.getHeaders().getContentType());
        assertArrayEquals(new byte[]{1, 2, 3}, entity.getBody());
    }}
