package com.simesa.backend.service;

import com.simesa.backend.dto.OrderSyncConflict;
import com.simesa.backend.dto.OrderSyncItem;
import com.simesa.backend.dto.OrderSyncOrder;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para OrderSyncApplier (CH-M03-08 + regresión M4:
 * MODULO4_BACKEND_SPEC.md §9.1 Y-50..Y-53 / §6.5): Mockito puro, sin contexto Spring.
 * <p>
 * Doctrina offline de M4: sin reservas y sin validación de stock (RN-05); rechazo de
 * PREPARING/READY en lotes de cliente con el literal «Transición exclusiva del área
 * de cocina»; sellado de sentAt con el reloj del servidor al aplicar comandas SENT.
 */
@ExtendWith(MockitoExtension.class)
class OrderSyncApplierTest {

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private DiningTableRepository diningTableRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ItemModifierRepository itemModifierRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductService productService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderSyncApplier orderSyncApplier;

    private DiningTable table;
    private User waiter;
    private Product product;

    @BeforeEach
    void setUp() {
        table = new DiningTable();
        table.setId(10);
        table.setNumberIdentifier("M-01");
        table.setStatus(TableStatus.AVAILABLE);
        table.setIsActive(true);
        waiter = new User();
        waiter.setId(5);
        product = new Product();
        product.setId(20);
        product.setName("Cerveza");
        product.setIsComposite(false);
        product.setBasePrice(BigDecimal.TEN);
        product.setDestinationArea("Cocina");
        product.setIsActive(true);
    }

    private OrderSyncOrder payload(OrderStatus status, List<OrderSyncItem> items) {
        return new OrderSyncOrder(UUID.randomUUID(), 10, 5, 2, "Cliente", null, status,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5), items);
    }

    private OrderSyncItem itemPayload(ItemStatus status) {
        return new OrderSyncItem(UUID.randomUUID(), 20, 1, BigDecimal.ONE, status,
                "Cocina", null, OffsetDateTime.now(ZoneOffset.UTC), null);
    }

    @Test
    @DisplayName("Y-50: crear item PREPARING offline responde INVALID_TRANSITION sin escribir la comanda")
    void testCreateItemPreparingOfflineRejected() {
        OrderSyncOrder orderPayload = payload(OrderStatus.OPEN, List.of(itemPayload(ItemStatus.PREPARING)));
        when(customerOrderRepository.findByClientUuid(orderPayload.clientUuid())).thenReturn(Optional.empty());
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(10), anyList())).thenReturn(false);

        OrderSyncApplier.Outcome outcome = orderSyncApplier.apply(orderPayload, 5, "waiter");

        assertFalse(outcome.applied());
        OrderSyncConflict conflict = outcome.conflict();
        assertEquals("INVALID_TRANSITION", conflict.type());
        // Literal M4 (antes «Transición reservada al Módulo 4», §11.18)
        assertEquals("Transición exclusiva del área de cocina", conflict.message());
        assertNotNull(conflict.itemClientUuid());
        // la comanda no se escribe: el lote se valida entero antes de persistir
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
        verify(orderItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("Y-51: actualizar item a PREPARING offline responde INVALID_TRANSITION y el servidor no cambia")
    void testUpdateItemToPreparingOfflineRejected() {
        CustomerOrder server = new CustomerOrder();
        server.setId(100);
        server.setClientUuid(UUID.randomUUID());
        server.setTable(table);
        server.setUser(waiter);
        server.setDinersCount(2);
        server.setStatus(OrderStatus.OPEN);
        server.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC).minusHours(1));
        // payload más reciente que el servidor (LWW) y transición OPEN→SENT válida para waiter
        OrderSyncOrder orderPayload = payload(OrderStatus.SENT, List.of(itemPayload(ItemStatus.PREPARING)));
        when(customerOrderRepository.findByClientUuid(orderPayload.clientUuid())).thenReturn(Optional.of(server));

        OrderSyncApplier.Outcome outcome = orderSyncApplier.apply(orderPayload, 5, "waiter");

        assertFalse(outcome.applied());
        assertEquals("INVALID_TRANSITION", outcome.conflict().type());
        assertEquals("Transición exclusiva del área de cocina", outcome.conflict().message());
        // el servidor queda intacto: ni estado ni ítems ni mesa
        assertEquals(OrderStatus.OPEN, server.getStatus());
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
        verify(orderItemRepository, never()).save(any());
        verify(diningTableRepository, never()).save(any(DiningTable.class));
    }

    @Test
    @DisplayName("Y-52: comanda creada offline en SENT se aplica sin reservas ni validación y con sentAt del servidor")
    void testCreateSentOrderOfflineStampsServerSentAt() {
        OrderSyncOrder orderPayload = payload(OrderStatus.SENT, List.of(itemPayload(ItemStatus.PENDING)));
        when(customerOrderRepository.findByClientUuid(orderPayload.clientUuid())).thenReturn(Optional.empty());
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(10), anyList())).thenReturn(false);
        when(productRepository.findById(20)).thenReturn(Optional.of(product));
        // RN-05 offline: la validación de stock NO bloquea; isProductAvailable solo alimenta alertas
        when(productService.isProductAvailable(20, 1)).thenReturn(true);
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderItemRepository.save(any(com.simesa.backend.model.OrderItem.class))).thenAnswer(inv -> {
            com.simesa.backend.model.OrderItem saved = inv.getArgument(0);
            saved.setId(500);
            return saved;
        });
        when(itemModifierRepository.findByOrderItemId(500)).thenReturn(List.of());

        OrderSyncApplier.Outcome outcome = orderSyncApplier.apply(orderPayload, 5, "waiter");

        assertTrue(outcome.applied(), "la comanda offline se aplica sin validación de stock (RN-05)");
        assertNull(outcome.conflict());
        // sentAt sellado con el reloj del servidor al aplicar (§6.5.3 / §11.4), nunca null
        ArgumentCaptor<CustomerOrder> orderCaptor = ArgumentCaptor.forClass(CustomerOrder.class);
        verify(customerOrderRepository).save(orderCaptor.capture());
        assertNotNull(orderCaptor.getValue().getSentAt());
        assertEquals(OrderStatus.SENT, orderCaptor.getValue().getStatus());
        assertNotNull(outcome.serverOrder());
        assertNotNull(outcome.serverOrder().sentAt(), "la cola FIFO del KDS es total y determinista (§11.4)");
        assertTrue(outcome.stockAlerts().isEmpty());
        // guard estructural §6.5: el applier no conoce reservas ni recetas — offline jamás reserva
        for (Field field : OrderSyncApplier.class.getDeclaredFields()) {
            assertNotEquals(com.simesa.backend.repository.SupplyReservationRepository.class, field.getType(),
                    "el applier offline no debe depender de supply_reservations (§6.5.1)");
        }
    }

    @Test
    @DisplayName("Y-53: comanda offline sin stock se aplica y reporta stockAlerts (comportamiento M3 intacto)")
    void testCreateOfflineOrderWithoutStockAppliesWithAlert() {
        product.setStockCurrent(BigDecimal.ZERO);
        OrderSyncOrder orderPayload = payload(OrderStatus.OPEN, List.of(itemPayload(ItemStatus.PENDING)));
        when(customerOrderRepository.findByClientUuid(orderPayload.clientUuid())).thenReturn(Optional.empty());
        when(diningTableRepository.findById(10)).thenReturn(Optional.of(table));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(10), anyList())).thenReturn(false);
        when(productRepository.findById(20)).thenReturn(Optional.of(product));
        // sin stock: el ítem se acepta y se registra la alerta, la comanda NO se bloquea
        when(productService.isProductAvailable(20, 1)).thenReturn(false);
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderItemRepository.save(any(com.simesa.backend.model.OrderItem.class))).thenAnswer(inv -> {
            com.simesa.backend.model.OrderItem saved = inv.getArgument(0);
            saved.setId(500);
            return saved;
        });
        when(itemModifierRepository.findByOrderItemId(500)).thenReturn(List.of());

        OrderSyncApplier.Outcome outcome = orderSyncApplier.apply(orderPayload, 5, "waiter");

        assertTrue(outcome.applied());
        assertNull(outcome.conflict());
        assertEquals(1, outcome.stockAlerts().size());
        assertEquals(20, outcome.stockAlerts().get(0).productId());
        assertEquals("Cerveza", outcome.stockAlerts().get(0).productName());
        assertEquals(0, BigDecimal.ONE.compareTo(outcome.stockAlerts().get(0).required()));
        assertEquals(0, BigDecimal.ZERO.compareTo(outcome.stockAlerts().get(0).available()));
        assertEquals(orderPayload.clientUuid(), outcome.stockAlerts().get(0).orderClientUuid());
        assertTrue(outcome.stockAlerts().get(0).message().contains("se aceptó la comanda offline"));
    }
}
