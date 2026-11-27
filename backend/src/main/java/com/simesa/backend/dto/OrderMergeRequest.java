package com.simesa.backend.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Solicitud de fusión de comanda origen dentro de la comanda destino (RF-15, CH-M03-05).
 */
public record OrderMergeRequest(
        @NotNull(message = "La comanda origen es obligatoria") Integer sourceOrderId) {
}
