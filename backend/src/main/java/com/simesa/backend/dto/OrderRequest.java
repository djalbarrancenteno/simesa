package com.simesa.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Solicitud de apertura de comanda (RF-13, RN-06, RF-12, CH-M03-03).
 * <p>
 * El {@code userId} solo puede asignarse cuando el usuario autenticado es {@code admin}.
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.4.1}.
 */
public record OrderRequest(
        UUID clientUuid,
        @NotNull(message = "La mesa es obligatoria") Integer tableId,
        Integer userId,
        @Min(value = 1, message = "El número de comensales debe ser mayor o igual a 1") Integer dinersCount,
        @Size(max = 150, message = "El nombre del cliente no puede exceder 150 caracteres") String clientName,
        @Size(max = 30, message = "La identificación fiscal no puede exceder 30 caracteres") String clientTaxId) {

    public OrderRequest {
        if (dinersCount == null) {
            dinersCount = 1;
        }
    }
}
