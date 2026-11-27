package com.simesa.backend.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Solicitud de lote de sincronización offline (RNF-01, RNF-09, CH-M03-08).
 * <p>
 * Límite del lote: máximo 50 comandas, máximo 200 ítems por comanda y máximo 20
 * modificadores por ítem. El lote no puede estar vacío.
 */
public record OrderSyncRequest(
        @Size(max = 50, message = "El identificador del dispositivo no puede exceder 50 caracteres") String deviceId,
        @NotEmpty(message = "El lote de sincronización no puede estar vacío")
        @Size(max = 50, message = "El lote de sincronización excede el máximo de 50 comandas")
        List<OrderSyncOrder> orders) {
}
