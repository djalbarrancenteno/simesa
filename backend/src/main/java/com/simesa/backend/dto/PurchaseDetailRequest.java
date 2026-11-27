package com.simesa.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Línea de detalle de una factura de compra (CH-M02-08, RF-27).
 */
public record PurchaseDetailRequest(
        @NotNull(message = "El insumo es obligatorio") Integer supplyId,
        @NotNull(message = "La cantidad comprada es obligatoria")
        @Positive(message = "La cantidad comprada debe ser mayor a cero") BigDecimal quantityPurchased,
        @NotNull(message = "El costo unitario es obligatorio")
        @Positive(message = "El costo unitario debe ser mayor a cero") BigDecimal unitCost) {
}
