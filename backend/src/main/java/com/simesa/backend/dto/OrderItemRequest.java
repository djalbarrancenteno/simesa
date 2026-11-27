package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Solicitud de alta de ítem en una comanda (RF-16, RN-04, RN-05, CH-M03-06).
 * <p>
 * El snapshot de {@code unitPrice} y {@code destinationArea} se toma del producto cuando no se
 * envían. Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.4.6}.
 */
public record OrderItemRequest(
        UUID clientUuid,
        @NotNull(message = "El producto es obligatorio") Integer productId,
        @NotNull(message = "La cantidad debe ser mayor o igual a 1") @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1") Integer quantity,
        @DecimalMin(value = "0.0", inclusive = true, message = "El precio unitario no puede ser negativo") BigDecimal unitPrice,
        String destinationArea,
        @Size(max = 255, message = "Las notas no pueden exceder 255 caracteres") String notes,
        List<ModifierRequest> modifiers) {

    public OrderItemRequest {
        if (modifiers == null) {
            modifiers = List.of();
        }
    }
}
