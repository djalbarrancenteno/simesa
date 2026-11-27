package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Solicitud de creación o actualización de un producto (CH-M02-02, CH-M02-03, RF-07).
 */
public record ProductRequest(
        @NotNull(message = "La categoría es obligatoria") Integer categoryId,
        @NotBlank(message = "El nombre del producto es obligatorio") String name,
        String description,
        @NotNull(message = "El precio base es obligatorio")
        @Positive(message = "El precio base debe ser mayor a cero") BigDecimal basePrice,
        Boolean isComposite,
        @DecimalMin(value = "0.0", inclusive = true, message = "El stock no puede ser negativo") BigDecimal stockCurrent,
        String destinationArea,
        Boolean isActive) {
}
