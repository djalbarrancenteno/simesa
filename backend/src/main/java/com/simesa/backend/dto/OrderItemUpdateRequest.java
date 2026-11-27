package com.simesa.backend.dto;

import com.simesa.backend.model.enums.ItemStatus;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Solicitud de actualización de ítem de comanda (RF-17, §4.4.7, CH-M03-07).
 * <p>
 * Todos los campos son opcionales; al menos uno debe enviarse o se responde 400
 * {@code "Debe indicar al menos un campo a modificar"}.
 */
public record OrderItemUpdateRequest(
        Integer quantity,
        String notes,
        List<ModifierRequest> modifiers,
        ItemStatus status,
        String reason,
        Integer authorizedByUserId) {

    public OrderItemUpdateRequest {
        if (modifiers == null) {
            modifiers = List.of();
        }
    }
}
