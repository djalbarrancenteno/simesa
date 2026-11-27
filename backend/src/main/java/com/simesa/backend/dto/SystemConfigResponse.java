package com.simesa.backend.dto;

import com.simesa.backend.model.SystemConfig;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Respuesta de la fila única de parámetros globales
 * ({@code MODULO5_BACKEND_SPEC.md §4.7.1}). Todo rol autenticado la necesita para
 * mostrar montos (tasa y al�cuotas vigentes); la modifica solo el Administrador.
 */
public record SystemConfigResponse(
        String companyName,
        String companyTaxId,
        String address,
        String phone,
        String logoPath,
        BigDecimal exchangeRate,
        BigDecimal ivaPercentage,
        BigDecimal igtfPercentage,
        OffsetDateTime updatedAt) {

    public static SystemConfigResponse from(SystemConfig config) {
        return new SystemConfigResponse(
                config.getCompanyName(),
                config.getCompanyTaxId(),
                config.getAddress(),
                config.getPhone(),
                config.getLogoPath(),
                config.getExchangeRate(),
                config.getIvaPercentage(),
                config.getIgtfPercentage(),
                config.getUpdatedAt());
    }
}
