package com.simesa.backend.dto;

import com.simesa.backend.model.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Solicitud de transición de estado de comanda (RF-13, RF-21, RN-01, CH-M03-07).
 * <p>
 * {@code reason} es obligatorio cuando el destino es {@code CANCELLED}.
 */
public record OrderStatusUpdateRequest(
        @NotNull(message = "El estado de la comanda es obligatorio") OrderStatus status,
        @Size(max = 255, message = "El motivo de anulación no puede exceder 255 caracteres") String reason) {
}
