package com.simesa.backend.dto;

import com.simesa.backend.model.enums.TableStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Solicitud de cambio de estado operativo de una mesa (CH-M03-02, RF-12).
 * <p>
 * El estado se envía como código en inglés (ej. {@code AVAILABLE}); la etiqueta en español
 * se expone solo en las respuestas mediante {@code statusLabel}.
 */
public record TableStatusRequest(
        @NotNull(message = "El estado de la mesa es obligatorio")
        TableStatus status) {
}
