package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Solicitud de actualización de la fila única de parámetros globales
 * (RF-30, RF-31; {@code MODULO5_BACKEND_SPEC.md §4.7.2}).
 * <p>
 * Exclusiva del Administrador. Actualiza SIEMPRE la fila {@code id = 1}
 * (no crea ni borra; 404 si falta). Los cambios aplican de forma inmediata en los
 * cobros subsiguientes; las facturas emitidas no se recalculan (RN-07).
 */
public record SystemConfigRequest(
        @NotBlank(message = "El nombre de la empresa es obligatorio")
        @Size(max = 150, message = "El nombre de la empresa no puede exceder 150 caracteres")
        String companyName,
        @NotBlank(message = "El RIF de la empresa es obligatorio")
        @Size(max = 30, message = "El RIF de la empresa no puede exceder 30 caracteres")
        String companyTaxId,
        @NotBlank(message = "La dirección es obligatoria")
        String address,
        @NotBlank(message = "El teléfono es obligatorio")
        @Size(max = 50, message = "El teléfono no puede exceder 50 caracteres")
        String phone,
        @Size(max = 255, message = "La ruta del logotipo no puede exceder 255 caracteres")
        String logoPath,
        @NotNull(message = "La tasa de cambio debe ser mayor que cero")
        @DecimalMin(value = "0.0001", message = "La tasa de cambio debe ser mayor que cero")
        BigDecimal exchangeRate,
        @NotNull(message = "El porcentaje de IVA no puede ser negativo")
        @DecimalMin(value = "0.0", message = "El porcentaje de IVA no puede ser negativo")
        BigDecimal ivaPercentage,
        @NotNull(message = "El porcentaje de IGTF no puede ser negativo")
        @DecimalMin(value = "0.0", message = "El porcentaje de IGTF no puede ser negativo")
        BigDecimal igtfPercentage) {
}
