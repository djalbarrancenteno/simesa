package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Solicitud de ajuste manual de inventario o merma (CH-M02-10, RF-29).
 * El usuario responsable se resuelve del contexto de seguridad (auditoría).
 */
public record InventoryAdjustmentRequest(
        @NotNull(message = "El insumo es obligatorio") Integer supplyId,
        @NotNull(message = "El usuario responsable es obligatorio") Integer userId,
        @NotBlank(message = "El tipo de ajuste es obligatorio") String adjustmentType,
        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser mayor a cero") BigDecimal quantity,
        @NotBlank(message = "El motivo es obligatorio") String reason) {
}
