package com.simesa.backend.service;

import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderSyncConflict;
import com.simesa.backend.dto.OrderSyncItem;
import com.simesa.backend.dto.OrderSyncOrder;
import com.simesa.backend.dto.OrderSyncRequest;
import com.simesa.backend.dto.OrderSyncResponse;
import com.simesa.backend.dto.StockAlert;
import com.simesa.backend.exception.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Orquesta el lote de sincronización offline (CH-M03-08, §6): valida límites, aplica cada
 * comanda del lote y compone la respuesta {@code applied/conflicts/serverOrders/stockAlerts}.
 */
@Service
public class OrderSyncService {

    public static final int MAX_ORDERS_PER_BATCH = 50;
    public static final int MAX_ITEMS_PER_ORDER = 200;
    public static final int MAX_MODIFIERS_PER_ITEM = 20;

    private final OrderSyncApplier orderSyncApplier;

    public OrderSyncService(OrderSyncApplier orderSyncApplier) {
        this.orderSyncApplier = orderSyncApplier;
    }

    /**
     * Sincroniza el lote offline: aplica comandas con transacciones independientes por comanda
     * y devuelve el resultado agregado.
     */
    @Transactional(readOnly = true)
    public OrderSyncResponse sync(OrderSyncRequest request, Integer userId, String role) {
        List<OrderSyncOrder> orders = request != null ? request.orders() : null;
        if (orders == null || orders.isEmpty()) {
            throw ApiException.badRequest("El lote de sincronización no puede estar vacío");
        }
        if (orders.size() > MAX_ORDERS_PER_BATCH) {
            throw ApiException.badRequest("El lote de sincronización excede el máximo de 50 comandas");
        }

        List<String> applied = new ArrayList<>();
        List<OrderSyncConflict> conflicts = new ArrayList<>();
        List<OrderResponse> serverOrders = new ArrayList<>();
        List<StockAlert> stockAlerts = new ArrayList<>();

        for (OrderSyncOrder orderPayload : orders) {
            if (orderPayload.items() != null && orderPayload.items().size() > MAX_ITEMS_PER_ORDER) {
                throw ApiException.badRequest("La comanda excede el máximo de 200 ítems");
            }
            if (orderPayload.items() != null) {
                for (OrderSyncItem itemPayload : orderPayload.items()) {
                    if (itemPayload.modifiers() != null && itemPayload.modifiers().size() > MAX_MODIFIERS_PER_ITEM) {
                        throw ApiException.badRequest("El ítem excede el máximo de 20 modificadores");
                    }
                }
            }
            OrderSyncApplier.Outcome outcome = orderSyncApplier.apply(orderPayload, userId, role);
            if (outcome.applied()) {
                applied.add(orderPayload.clientUuid().toString());
            }
            if (outcome.conflict() != null) {
                conflicts.add(outcome.conflict());
            }
            if (outcome.serverOrder() != null) {
                serverOrders.add(outcome.serverOrder());
            }
            stockAlerts.addAll(outcome.stockAlerts());
        }

        return new OrderSyncResponse(applied, conflicts, serverOrders, stockAlerts);
    }
}
