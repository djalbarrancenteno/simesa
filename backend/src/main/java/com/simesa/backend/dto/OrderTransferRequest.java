package com.simesa.backend.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Solicitud de traslado de comanda a otra mesa (RF-15, CH-M03-05).
 */
public record OrderTransferRequest(
        @NotNull(message = "La mesa destino es obligatoria") Integer targetTableId,
        Integer targetUserId) {
}
