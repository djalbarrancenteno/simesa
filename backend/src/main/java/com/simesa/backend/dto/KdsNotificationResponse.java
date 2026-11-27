package com.simesa.backend.dto;

import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.OrderItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Notificación visual en sala: comanda con comida lista esperando ser recogida
 * (RF-20 paso 4, CH-M04-03, {@code MODULO4_BACKEND_SPEC.md §4.3.2 / §4.5.2}).
 * <p>
 * {@code readyItemNames} lista los nombres de los ítems en {@code READY} por {@code id} ASC;
 * un ítem {@code DELIVERED} ya no notifica. {@code tableNumber} mapea
 * {@code DiningTable.numberIdentifier} (decisión {@code MODULO4_BACKEND_SPEC.md §11.12}).
 */
public record KdsNotificationResponse(
        Integer orderId,
        String tableNumber,
        String sectorName,
        Integer readyItemsCount,
        List<String> readyItemNames) {

    public static KdsNotificationResponse from(CustomerOrder order, List<OrderItem> readyItems) {
        List<String> readyItemNames = new ArrayList<>();
        if (readyItems != null) {
            readyItems.stream()
                    .sorted(Comparator.comparing(OrderItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .forEach(item -> readyItemNames.add(item.getProduct() != null
                            ? item.getProduct().getName()
                            : null));
        }
        return new KdsNotificationResponse(
                order.getId(),
                order.getTable() != null ? order.getTable().getNumberIdentifier() : null,
                order.getTable() != null && order.getTable().getSector() != null
                        ? order.getTable().getSector().getName()
                        : null,
                readyItems != null ? readyItems.size() : 0,
                readyItemNames);
    }
}
