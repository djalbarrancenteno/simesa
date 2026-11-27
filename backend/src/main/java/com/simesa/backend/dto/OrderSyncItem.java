package com.simesa.backend.dto;

import com.simesa.backend.model.enums.ItemStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Ítem individual dentro de una comanda del lote de sincronización offline (CH-M03-08).
 * <p>
 * Al crear: solo {@code PENDING} | {@code CANCELLED}; al actualizar: {@code DELIVERED} o {@code CANCELLED}.
 */
public record OrderSyncItem(
        @NotNull(message = "El identificador offline del ítem es obligatorio") UUID clientUuid,
        @NotNull(message = "El producto es obligatorio") Integer productId,
        @NotNull(message = "La cantidad debe ser mayor o igual a 1") @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1") Integer quantity,
        @DecimalMin(value = "0.0", inclusive = true, message = "El precio unitario no puede ser negativo") BigDecimal unitPrice,
        ItemStatus status,
        String destinationArea,
        @Size(max = 255, message = "Las notas no pueden exceder 255 caracteres") String notes,
        OffsetDateTime updatedAt,
        @Size(max = 20, message = "El ítem excede el máximo de 20 modificadores") List<ModifierRequest> modifiers) {

    public OrderSyncItem {
        if (status == null) {
            status = ItemStatus.PENDING;
        }
        if (modifiers == null) {
            modifiers = List.of();
        }
    }
}
