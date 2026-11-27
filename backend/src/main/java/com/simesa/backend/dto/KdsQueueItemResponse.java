package com.simesa.backend.dto;

import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ítem de la cola KDS: vista reducida y calculada del ítem de comanda
 * (RF-20, CH-M04-03, {@code MODULO4_BACKEND_SPEC.md §4.3.1 / §4.5.2}).
 * <p>
 * {@code elapsedMinutes} se calcula al construir la respuesta (nunca se persiste, §11.18):
 * minutos enteros truncados entre {@code itemCreatedAt} y el instante de la respuesta en UTC,
 * nunca negativos ({@code MODULO4_BACKEND_SPEC.md §3.2 / §9.1 KDS-09}).
 */
public record KdsQueueItemResponse(
        Integer itemId,
        String productName,
        Integer quantity,
        String status,
        String statusLabel,
        String notes,
        List<String> modifierNames,
        OffsetDateTime itemCreatedAt,
        long elapsedMinutes) {

    public static KdsQueueItemResponse from(OrderItem item,
                                            List<ItemModifier> modifiers,
                                            OffsetDateTime now) {
        List<String> modifierNames = new ArrayList<>();
        if (modifiers != null) {
            modifiers.stream()
                    .sorted(Comparator.comparing(ItemModifier::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .forEach(modifier -> modifierNames.add(modifier.getModifierName()));
        }
        return new KdsQueueItemResponse(
                item.getId(),
                item.getProduct() != null ? item.getProduct().getName() : null,
                item.getQuantity(),
                item.getStatus() != null ? item.getStatus().getCode() : null,
                item.getStatus() != null ? item.getStatus().getLabel() : null,
                item.getNotes(),
                modifierNames,
                item.getCreatedAt(),
                elapsedMinutes(item.getCreatedAt(), now));
    }

    /** Minutos enteros (truncados) entre la creación del ítem y el instante de la respuesta;
     * {@code 0} si la marca falta o aún no ha pasado (nunca negativo). */
    private static long elapsedMinutes(OffsetDateTime itemCreatedAt, OffsetDateTime now) {
        if (itemCreatedAt == null || now == null) {
            return 0L;
        }
        long minutes = Duration.between(itemCreatedAt, now).toMinutes();
        return Math.max(0L, minutes);
    }
}
