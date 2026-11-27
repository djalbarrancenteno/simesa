package com.simesa.backend.dto;

/**
 * Bloque de identidad del establecimiento reflejado en precuentas y comprobantes
 * (RF-30: «de forma est�ndar en los comprobantes de venta y precuentas»).
 * Fuente: fila �nica de {@code system_config} ({@code MODULO5_BACKEND_SPEC.md §4.3 / §4.7}).
 */
public record CompanyResponse(
        String companyName,
        String companyTaxId,
        String address,
        String phone,
        String logoPath) {

    /** F�brica desde la fila �nica de configuraci�n. */
    public static CompanyResponse from(com.simesa.backend.model.SystemConfig config) {
        return new CompanyResponse(
                config.getCompanyName(),
                config.getCompanyTaxId(),
                config.getAddress(),
                config.getPhone(),
                config.getLogoPath());
    }
}
