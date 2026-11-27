package com.simesa.backend.dto;

import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Comanda individual dentro del lote de sincronización offline (CH-M03-08).
 * <p>
 * {@code updatedAt} se usa solo para comparación LWW (el servidor no persiste el valor del cliente).
 * Al crear: solo {@code OPEN} | {@code SENT}; al actualizar: transiciones válidas según el rol.
 */
public record OrderSyncOrder(
        @NotNull(message = "El identificador offline de la comanda es obligatorio") UUID clientUuid,
        @NotNull(message = "La mesa es obligatoria") Integer tableId,
        @NotNull(message = "El usuario es obligatorio") Integer userId,
        @Min(value = 1, message = "El número de comensales debe ser mayor o igual a 1") Integer dinersCount,
        @Size(max = 150, message = "El nombre del cliente no puede exceder 150 caracteres") String clientName,
        @Size(max = 30, message = "La identificación fiscal no puede exceder 30 caracteres") String clientTaxId,
        @NotNull(message = "El estado de la comanda es obligatorio") OrderStatus status,
        @NotNull(message = "La marca de tiempo es obligatoria") OffsetDateTime updatedAt,
        @Size(max = 200, message = "La comanda excede el máximo de 200 ítems") List<OrderSyncItem> items) {

    public OrderSyncOrder {
        if (dinersCount == null) {
            dinersCount = 1;
        }
        if (items == null) {
            items = List.of();
        }
    }
}
