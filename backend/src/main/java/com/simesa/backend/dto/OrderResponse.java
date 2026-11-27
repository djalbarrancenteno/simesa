package com.simesa.backend.dto;

import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Respuesta de comanda con ítems, totales calculados y estado etiquetado (RF-13, RF-16, RF-17, CH-M03-03/06/07).
 * <p>
 * {@code subtotal} y {@code itemsCount} se calculan sobre los ítems con estado distinto de
 * {@code CANCELLED} (§4.5.5). La etiqueta en español se arma desde el enum ({@code statusLabel}).
 * <p>
 * (M4) {@code sentAt}: sello UTC de la transmisión a despacho (RF-19,
 * {@code MODULO4_BACKEND_SPEC.md §4.5.1}); ISO-8601 con sufijo {@code Z}, {@code null}
 * si la comanda no ha sido transmitida. Solo lectura: lo sella el servidor.
 */
public record OrderResponse(
        Integer id,
        UUID clientUuid,
        Integer tableId,
        String tableNumberIdentifier,
        Integer userId,
        String userFullName,
        Integer dinersCount,
        String clientName,
        String clientTaxId,
        OrderStatus status,
        String statusLabel,
        OffsetDateTime sentAt,
        List<OrderItemResponse> items,
        BigDecimal subtotal,
        Integer itemsCount,
        String syncStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** Constructor de conveniencia retrocompatible (comanda no transmitida, {@code sentAt = null}). */
    public OrderResponse(Integer id,
                          UUID clientUuid,
                          Integer tableId,
                          String tableNumberIdentifier,
                          Integer userId,
                          String userFullName,
                          Integer dinersCount,
                          String clientName,
                          String clientTaxId,
                          OrderStatus status,
                          String statusLabel,
                          List<OrderItemResponse> items,
                          BigDecimal subtotal,
                          Integer itemsCount,
                          String syncStatus,
                          OffsetDateTime createdAt,
                          OffsetDateTime updatedAt) {
        this(id, clientUuid, tableId, tableNumberIdentifier, userId, userFullName, dinersCount,
                clientName, clientTaxId, status, statusLabel, null, items, subtotal, itemsCount,
                syncStatus, createdAt, updatedAt);
    }

    public static OrderResponse from(CustomerOrder order,
                                     List<OrderItem> items,
                                     Map<Integer, List<ItemModifier>> modifiersByItemId) {
        List<OrderItemResponse> itemResponses = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int itemsCount = 0;

        if (items != null) {
            List<OrderItem> sortedItems = items.stream()
                    .sorted(Comparator.comparing(OrderItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            for (OrderItem item : sortedItems) {
                List<ItemModifier> modifiers = modifiersByItemId != null
                        ? modifiersByItemId.getOrDefault(item.getId(), List.of())
                        : List.of();
                OrderItemResponse itemResponse = OrderItemResponse.from(item, modifiers);
                itemResponses.add(itemResponse);
                if (item.getStatus() != ItemStatus.CANCELLED) {
                    subtotal = subtotal.add(itemResponse.lineTotal());
                    itemsCount++;
                }
            }
        }

        return new OrderResponse(
                order.getId(),
                order.getClientUuid(),
                order.getTable() != null ? order.getTable().getId() : null,
                order.getTable() != null ? order.getTable().getNumberIdentifier() : null,
                order.getUser() != null ? order.getUser().getId() : null,
                order.getUser() != null ? order.getUser().getFullName() : null,
                order.getDinersCount(),
                order.getClientName(),
                order.getClientTaxId(),
                order.getStatus(),
                order.getStatus() != null ? order.getStatus().getLabel() : null,
                order.getSentAt(),
                itemResponses,
                subtotal,
                itemsCount,
                order.getSyncStatus(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
