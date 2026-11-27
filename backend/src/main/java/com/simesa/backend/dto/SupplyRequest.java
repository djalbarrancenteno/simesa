package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/**
 * Solicitud de creación o actualización de un insumo / suministro (CH-M02-06, RF-25).
 */
public record SupplyRequest(
        @NotBlank(message = "El código del insumo es obligatorio") String code,
        @NotBlank(message = "El nombre del insumo es obligatorio") String name,
        @NotBlank(message = "La unidad base es obligatoria") String unitBase,
        @NotBlank(message = "La unidad de compra es obligatoria") String unitPurchase,
        @DecimalMin(value = "0.0", inclusive = true, message = "El factor de conversión no puede ser negativo") BigDecimal conversionFactor,
        @DecimalMin(value = "0.0", inclusive = true, message = "El costo unitario no puede ser negativo") BigDecimal unitCost,
        @DecimalMin(value = "0.0", inclusive = true, message = "El stock no puede ser negativo") BigDecimal stockCurrent,
        @DecimalMin(value = "0.0", inclusive = true, message = "El stock mínimo no puede ser negativo") BigDecimal minStock,
        Boolean isActive) {
}
