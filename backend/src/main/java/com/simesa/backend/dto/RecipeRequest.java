package com.simesa.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Solicitud de creación o actualización de una línea de receta (CH-M02-03, RF-08).
 */
public record RecipeRequest(
        @NotNull(message = "El producto es obligatorio") Integer productId,
        @NotNull(message = "El insumo es obligatorio") Integer supplyId,
        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser mayor a cero") BigDecimal quantity) {
}
