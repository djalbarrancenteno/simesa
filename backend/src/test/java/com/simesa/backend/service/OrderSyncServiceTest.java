package com.simesa.backend.service;

import com.simesa.backend.dto.ModifierRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderSyncConflict;
import com.simesa.backend.dto.OrderSyncItem;
import com.simesa.backend.dto.OrderSyncOrder;
import com.simesa.backend.dto.OrderSyncRequest;
import com.simesa.backend.dto.OrderSyncResponse;
import com.simesa.backend.dto.StockAlert;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.enums.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para OrderSyncService (CH-M03-08, RF-13, RNF-01, RNF-09).
 */
@ExtendWith(MockitoExtension.class)
class OrderSyncServiceTest {

    @Mock
    private OrderSyncApplier orderSyncApplier;

    @InjectMocks
    private OrderSyncService orderSyncService;

    private static OrderSyncOrder orderPayload() {
        return new OrderSyncOrder(UUID.randomUUID(), 10, 5, 2, "Cliente", null,
                OrderStatus.OPEN, OffsetDateTime.now(ZoneOffset.UTC), null);
    }

    private static OrderSyncItem itemPayload() {
        return new OrderSyncItem(UUID.randomUUID(), 20, 1, BigDecimal.ONE, null,
                "Cocina", null, OffsetDateTime.now(ZoneOffset.UTC), null);
    }

    private static OrderResponse sampleServerOrder() {
        return new OrderResponse(100, UUID.randomUUID(), 10, "M-01", 5, "Juan Perez", 2,
                "Cliente", null, OrderStatus.OPEN, "Abierta", List.of(), BigDecimal.ZERO, 0,
                "SYNCED", null, null);
    }

    @Test
    @DisplayName("CH-M03-08: Lote nulo responde 400")
    void testSyncNullRequest() {
        ApiException ex = assertThrows(ApiException.class,
                () -> orderSyncService.sync(null, 5, "waiter"));
        assertTrue(ex.getMessage().contains("no puede estar vacío"));
        verifyNoInteractions(orderSyncApplier);
    }

    @Test
    @DisplayName("CH-M03-08: Lote vacio responde 400")
    void testSyncEmptyBatch() {
        ApiException ex = assertThrows(ApiException.class,
                () -> orderSyncService.sync(new OrderSyncRequest("dev-01", List.of()), 5, "waiter"));
        assertTrue(ex.getMessage().contains("no puede estar vacío"));
        verifyNoInteractions(orderSyncApplier);
    }

    @Test
    @DisplayName("CH-M03-08: Lote con mas de 50 comandas responde 400")
    void testSyncBatchTooLarge() {
        List<OrderSyncOrder> orders = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            orders.add(orderPayload());
        }

        ApiException ex = assertThrows(ApiException.class,
                () -> orderSyncService.sync(new OrderSyncRequest("dev-01", orders), 5, "waiter"));
        assertTrue(ex.getMessage().contains("excede el máximo de 50"));
        verifyNoInteractions(orderSyncApplier);
    }

    @Test
    @DisplayName("CH-M03-08: Comanda con mas de 200 items responde 400")
    void testSyncOrderTooManyItems() {
        List<OrderSyncItem> items = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            items.add(itemPayload());
        }
        OrderSyncOrder payload = new OrderSyncOrder(UUID.randomUUID(), 10, 5, 1, null, null,
                OrderStatus.OPEN, OffsetDateTime.now(ZoneOffset.UTC), items);

        ApiException ex = assertThrows(ApiException.class,
                () -> orderSyncService.sync(new OrderSyncRequest("dev-01", List.of(payload)), 5, "waiter"));
        assertTrue(ex.getMessage().contains("máximo de 200 ítems"));
        verifyNoInteractions(orderSyncApplier);
    }

    @Test
    @DisplayName("CH-M03-08: Item con mas de 20 modificadores responde 400")
    void testSyncItemTooManyModifiers() {
        List<ModifierRequest> modifiers = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            modifiers.add(new ModifierRequest("Extra", BigDecimal.ZERO));
        }
        OrderSyncItem item = new OrderSyncItem(UUID.randomUUID(), 20, 1, BigDecimal.ONE, null,
                "Cocina", null, OffsetDateTime.now(ZoneOffset.UTC), modifiers);
        OrderSyncOrder payload = new OrderSyncOrder(UUID.randomUUID(), 10, 5, 1, null, null,
                OrderStatus.OPEN, OffsetDateTime.now(ZoneOffset.UTC), List.of(item));

        ApiException ex = assertThrows(ApiException.class,
                () -> orderSyncService.sync(new OrderSyncRequest("dev-01", List.of(payload)), 5, "waiter"));
        assertTrue(ex.getMessage().contains("máximo de 20 modificadores"));
        verifyNoInteractions(orderSyncApplier);
    }

    @Test
    @DisplayName("CH-M03-08: Comanda aplicada se reporta con sus alertas de stock")
    void testSyncAppliesOrders() {
        OrderSyncOrder payload = orderPayload();
        StockAlert alert = new StockAlert(payload.clientUuid(), 20, "Cerveza",
                BigDecimal.TWO, BigDecimal.ONE, "Stock insuficiente");
        when(orderSyncApplier.apply(payload, 5, "waiter"))
                .thenReturn(OrderSyncApplier.Outcome.applied(sampleServerOrder(), List.of(alert)));

        OrderSyncResponse response = orderSyncService.sync(
                new OrderSyncRequest("dev-01", List.of(payload)), 5, "waiter");

        assertEquals(List.of(payload.clientUuid().toString()), response.applied());
        assertTrue(response.conflicts().isEmpty());
        assertEquals(1, response.serverOrders().size());
        assertEquals(1, response.stockAlerts().size());
    }

    @Test
    @DisplayName("CH-M03-08: Comanda en conflicto se reporta sin aplicar")
    void testSyncReportsConflict() {
        OrderSyncOrder payload = orderPayload();
        OrderSyncConflict conflict = new OrderSyncConflict(payload.clientUuid(), null, "SERVER_NEWER",
                "El servidor tiene una versión más reciente", OffsetDateTime.now(ZoneOffset.UTC));
        when(orderSyncApplier.apply(payload, 5, "waiter"))
                .thenReturn(OrderSyncApplier.Outcome.conflict(conflict));

        OrderSyncResponse response = orderSyncService.sync(
                new OrderSyncRequest("dev-01", List.of(payload)), 5, "waiter");

        assertTrue(response.applied().isEmpty());
        assertEquals(1, response.conflicts().size());
        assertEquals("SERVER_NEWER", response.conflicts().get(0).type());
        assertTrue(response.serverOrders().isEmpty());
        assertTrue(response.stockAlerts().isEmpty());
    }
}
