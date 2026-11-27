package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Solicitud de modificador (extra o sustitución) sobre un ítem de comanda (RF-16, CH-M03-06).
 * <p>
 * {@code additionalCost} es el costo adicional sobre el precio unitario; default 0.
 */
public record ModifierRequest(
        @NotBlank(message = "El nombre del modificador es obligatorio")
        @Size(max = 100, message = "El nombre del modificador no puede exceder 100 caracteres")
        String modifierName,
        @DecimalMin(value = "0.0", inclusive = true, message = "El costo adicional no puede ser negativo") BigDecimal additionalCost) {

    public ModifierRequest {
        if (additionalCost == null) {
            additionalCost = BigDecimal.ZERO;
        }
    }
}
