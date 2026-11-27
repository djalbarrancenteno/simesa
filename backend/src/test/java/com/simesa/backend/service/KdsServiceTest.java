package com.simesa.backend.service;

import com.simesa.backend.dto.KdsNotificationResponse;
import com.simesa.backend.dto.KdsQueueItemResponse;
import com.simesa.backend.dto.KdsQueueOrderResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para KdsService (RF-19, RF-20, CH-M04-03,
 * MODULO4_BACKEND_SPEC.md §9.1 KDS-01..KDS-14): Mockito puro, sin contexto Spring.
 * <p>
 * El reloj se fija con {@link Clock#fixed} vía el constructor de pruebas de 5 args
 * (§3.3 regla 4) para que {@code elapsedMinutes} sea determinista.
 */
@ExtendWith(MockitoExtension.class)
class KdsServiceTest {

    /** Reloj fijo: la respuesta del KDS se sirve «a las 15:00 UTC». */
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-11-27T15:00:00Z"), ZoneOffset.UTC);

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ItemModifierRepository itemModifierRepository;

    @Mock
    private PreparationAreaRepository preparationAreaRepository;

    private KdsService kdsService;

    private DiningTable table;
    private User waiter;

    @BeforeEach
    void setUp() {
        // Constructor de pruebas (5 args, §3.3.4): reloj inyectable para KDS-09.
        kdsService = new KdsService(customerOrderRepository, orderItemRepository,
                itemModifierRepository, preparationAreaRepository, FIXED_CLOCK);

        Sector sector = new Sector("Salón Principal");
        sector.setId(1);
        table = new DiningTable();
        table.setId(10);
        table.setSector(sector);
        table.setNumberIdentifier("M-03");
        table.setStatus(TableStatus.OCCUPIED);
        table.setIsActive(true);
        waiter = new User();
        waiter.setId(5);
        waiter.setFullName("María González");
    }

    private CustomerOrder sentOrder(int id, String sentAtIso) {
        CustomerOrder order = new CustomerOrder();
        order.setId(id);
        order.setTable(table);
        order.setUser(waiter);
        order.setDinersCount(2);
        order.setStatus(OrderStatus.SENT);
        order.setSentAt(OffsetDateTime.parse(sentAtIso));
        return order;
    }

    private CustomerOrder openOrder(int id, String sentAtIso) {
        CustomerOrder order = sentOrder(id, sentAtIso);
        order.setStatus(OrderStatus.OPEN);
        return order;
    }

    private OrderItem kdsItem(int id, ItemStatus status, String destinationArea,
                             String createdAtIso, String productName) {
        Product product = new Product();
        product.setId(900 + id);
        product.setName(productName);
        OrderItem item = new OrderItem();
        item.setId(id);
        item.setOrder(null); // el servicio no usa item.order en la cola
        item.setProduct(product);
        item.setQuantity(2);
        item.setStatus(status);
        item.setDestinationArea(destinationArea);
        item.setNotes("Sin cebolla");
        item.setCreatedAt(OffsetDateTime.parse(createdAtIso));
        return item;
    }

    private ItemModifier modifier(int id, String name) {
        ItemModifier modifier = new ItemModifier();
        modifier.setId(id);
        modifier.setModifierName(name);
        modifier.setAdditionalCost(java.math.BigDecimal.ZERO);
        return modifier;
    }

    /** Lista mutable: el servicio ordena la lista devuelta por el repositorio (sort in place). */
    private ArrayList<CustomerOrder> mutableOrders(CustomerOrder... orders) {
        return new ArrayList<>(List.of(orders));
    }

    @Test
    @DisplayName("KDS-01: cola sin area muestra todas las comandas SENT con items PENDING/PREPARING/READY")
    void testQueueWithoutAreaShowsAllAreas() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        CustomerOrder orderB = sentOrder(13, "2026-11-27T14:05:00Z");
        OrderItem cocinaPending = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        OrderItem barraPreparing = kdsItem(306, ItemStatus.PREPARING, "Barra", "2026-11-27T14:02:31Z", "Jugo de Mora");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA, orderB));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(cocinaPending));
        when(orderItemRepository.findByOrderId(13)).thenReturn(List.of(barraPreparing));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue(null);

        assertEquals(2, queue.size(), "sin filtro de área: comandas de todas las áreas");
        assertEquals(1, queue.get(0).items().size());
        assertEquals(1, queue.get(1).items().size());
        assertEquals("M-03", queue.get(0).tableNumber());
        assertEquals("Salón Principal", queue.get(0).sectorName());
        assertEquals("María González", queue.get(0).waiterName());
        assertEquals(2, queue.get(0).dinersCount());
        assertNotNull(queue.get(0).sentAt());
        // sin filtro no se consulta el catálogo de áreas
        verifyNoInteractions(preparationAreaRepository);
    }

    @Test
    @DisplayName("KDS-02: cola con area=\"Cocina\" excluye los items de otras areas")
    void testQueueFilteredByArea() {
        PreparationArea cocinaArea = new PreparationArea();
        cocinaArea.setId(1);
        cocinaArea.setName("Cocina");
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        CustomerOrder orderB = sentOrder(13, "2026-11-27T14:05:00Z");
        OrderItem cocinaPending = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        OrderItem barraItem = kdsItem(306, ItemStatus.PENDING, "Barra", "2026-11-27T14:02:31Z", "Jugo de Mora");
        when(preparationAreaRepository.findByName("Cocina")).thenReturn(Optional.of(cocinaArea));
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA, orderB));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(cocinaPending, barraItem));
        when(orderItemRepository.findByOrderId(13)).thenReturn(List.of(barraItem));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue("Cocina");

        // la comanda 13 solo tiene ítems de Barra ⇒ sale de la cola filtrada
        assertEquals(1, queue.size());
        assertEquals(12, queue.get(0).orderId());
        assertEquals(1, queue.get(0).items().size());
        assertEquals(305, queue.get(0).items().get(0).itemId());
        assertEquals("Pasta Carbonara", queue.get(0).items().get(0).productName());
    }

    @Test
    @DisplayName("KDS-03: area inexistente responde 404 «Área de preparación no encontrada»")
    void testQueueUnknownAreaNotFound() {
        when(preparationAreaRepository.findByName("Parrilla")).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> kdsService.getQueue("Parrilla"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Área de preparación no encontrada", ex.getMessage());
        verify(customerOrderRepository, never()).findByStatus(any());
    }

    @Test
    @DisplayName("KDS-04: FIFO por sentAt ASC con desempate orderId ASC")
    void testQueueOrderedBySentAtThenOrderId() {
        CustomerOrder late = sentOrder(12, "2026-11-27T15:00:00Z");
        CustomerOrder earlyHighId = sentOrder(30, "2026-11-27T14:00:00Z");
        CustomerOrder earlyLowId = sentOrder(7, "2026-11-27T14:00:00Z");
        OrderItem any = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        // el repositorio devuelve el orden inverso: el servicio debe ordenar por sentAt/id
        when(customerOrderRepository.findByStatus(OrderStatus.SENT))
                .thenReturn(mutableOrders(late, earlyHighId, earlyLowId));
        when(orderItemRepository.findByOrderId(any())).thenReturn(List.of(any));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue(null);

        assertEquals(3, queue.size());
        assertEquals(7, queue.get(0).orderId(), "desempate por orderId ASC con sentAt igual");
        assertEquals(30, queue.get(1).orderId());
        assertEquals(12, queue.get(2).orderId(), "la última transmisión va al final (FIFO)");
    }

    @Test
    @DisplayName("KDS-05: los items se ordenan por itemCreatedAt ASC dentro de cada comanda")
    void testQueueItemsOrderedByCreatedAt() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem late = kdsItem(306, ItemStatus.PREPARING, "Cocina", "2026-11-27T14:05:00Z", "Jugo de Mora");
        OrderItem early = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:00Z", "Pasta Carbonara");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(late, early));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue(null);

        assertEquals(2, queue.get(0).items().size());
        assertEquals(305, queue.get(0).items().get(0).itemId(), "el ítem más antiguo primero");
        assertEquals(306, queue.get(0).items().get(1).itemId());
    }

    @Test
    @DisplayName("KDS-06: una comanda sale de la cola cuando no le quedan items del area")
    void testOrderLeavesQueueWhenAllItemsClosed() {
        CustomerOrder closed = sentOrder(12, "2026-11-27T14:03:00Z");
        CustomerOrder healthy = sentOrder(13, "2026-11-27T14:05:00Z");
        OrderItem delivered = kdsItem(305, ItemStatus.DELIVERED, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        OrderItem cancelled = kdsItem(306, ItemStatus.CANCELLED, "Cocina", "2026-11-27T14:02:31Z", "Jugo de Mora");
        OrderItem pending = kdsItem(307, ItemStatus.PENDING, "Cocina", "2026-11-27T14:04:00Z", "Tequeños");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(closed, healthy));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(delivered, cancelled));
        when(orderItemRepository.findByOrderId(13)).thenReturn(List.of(pending));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue(null);

        assertEquals(1, queue.size(), "la comanda sin ítems vivos desaparece de la cola");
        assertEquals(13, queue.get(0).orderId());
    }

    @Test
    @DisplayName("KDS-07: los items DELIVERED/CANCELLED nunca aparecen en items[]")
    void testQueueExcludesDeliveredAndCancelledItems() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem pending = kdsItem(301, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:00Z", "Pasta Carbonara");
        OrderItem preparing = kdsItem(302, ItemStatus.PREPARING, "Cocina", "2026-11-27T14:02:30Z", "Jugo de Mora");
        OrderItem delivered = kdsItem(303, ItemStatus.DELIVERED, "Cocina", "2026-11-27T14:02:40Z", "Tequeños");
        OrderItem cancelled = kdsItem(304, ItemStatus.CANCELLED, "Cocina", "2026-11-27T14:02:50Z", "Refresco");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(pending, preparing, delivered, cancelled));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueItemResponse> items = kdsService.getQueue(null).get(0).items();

        assertEquals(2, items.size());
        assertEquals(301, items.get(0).itemId());
        assertEquals(302, items.get(1).itemId());
    }

    @Test
    @DisplayName("KDS-08: las comandas OPEN/PREBILL/PAID/CANCELLED nunca entran en la cola")
    void testQueueOnlyQueriesSentOrders() {
        CustomerOrder sent = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem pending = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(sent));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(pending));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueOrderResponse> queue = kdsService.getQueue(null);

        // la única fuente de la cola es findByStatus(SENT): OPEN/PREBILL/PAID/CANCELLED
        // jamás se consultan y, por tanto, jamás aparecen (§4.3.1 regla 4).
        verify(customerOrderRepository, only()).findByStatus(OrderStatus.SENT);
        assertEquals(1, queue.size());
        assertEquals(12, queue.get(0).orderId());
    }

    @Test
    @DisplayName("KDS-09: elapsedMinutes con Clock fijado 30 min después ⇒ 30; nunca negativo")
    void testElapsedMinutesDeterministicAndNeverNegative() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        // creado 14:30: la respuesta se sirve a las 15:00 fijas ⇒ 30 minutos
        OrderItem thirtyMinutes = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:30:00Z", "Pasta Carbonara");
        // marca «futura» respecto al reloj fijo: nunca negativo, se trunca a 0
        OrderItem future = kdsItem(306, ItemStatus.PENDING, "Cocina", "2026-11-27T15:01:00Z", "Jugo de Mora");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(thirtyMinutes, future));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        List<KdsQueueItemResponse> items = kdsService.getQueue(null).get(0).items();

        assertEquals(30, items.get(0).elapsedMinutes());
        assertEquals(0, items.get(1).elapsedMinutes(), "nunca negativo (§3.2)");
    }

    @Test
    @DisplayName("KDS-10: modifierNames lista los modificadores por id ASC")
    void testModifierNamesOrderedById() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem pending = kdsItem(305, ItemStatus.PENDING, "Cocina", "2026-11-27T14:30:00Z", "Pasta Carbonara");
        when(customerOrderRepository.findByStatus(OrderStatus.SENT)).thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(pending));
        // el repositorio los devuelve en orden inverso: la respuesta los ordena por id ASC
        when(itemModifierRepository.findByOrderItemId(305))
                .thenReturn(List.of(modifier(2, "Extra queso cheddar"), modifier(1, "Doble shot")));

        List<KdsQueueItemResponse> items = kdsService.getQueue(null).get(0).items();

        assertEquals(List.of("Doble shot", "Extra queso cheddar"), items.get(0).modifierNames());
    }

    @Test
    @DisplayName("KDS-11: notificaciones con 2 items READY cuentan y nombran correctamente")
    void testNotificationsWithReadyItems() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem readyTequenos = kdsItem(302, ItemStatus.READY, "Cocina", "2026-11-27T14:02:30Z", "Tequeños");
        OrderItem readyPasta = kdsItem(301, ItemStatus.READY, "Cocina", "2026-11-27T14:02:00Z", "Pasta Carbonara");
        OrderItem delivered = kdsItem(303, ItemStatus.DELIVERED, "Cocina", "2026-11-27T14:02:40Z", "Refresco");
        OrderItem pending = kdsItem(304, ItemStatus.PENDING, "Cocina", "2026-11-27T14:02:50Z", "Jugo de Mora");
        when(customerOrderRepository.findByStatusIn(List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(readyTequenos, readyPasta, delivered, pending));

        List<KdsNotificationResponse> notifications = kdsService.getNotifications();

        assertEquals(1, notifications.size());
        assertEquals(12, notifications.get(0).orderId());
        assertEquals(2, notifications.get(0).readyItemsCount());
        // nombres por id ASC (301 antes que 302)
        assertEquals(List.of("Pasta Carbonara", "Tequeños"), notifications.get(0).readyItemNames());
        assertEquals("M-03", notifications.get(0).tableNumber());
        assertEquals("Salón Principal", notifications.get(0).sectorName());
    }

    @Test
    @DisplayName("KDS-12: al pasar un item READY a DELIVERED la comanda sale de /notifications")
    void testNotificationConsumedWhenItemDelivered() {
        CustomerOrder orderA = sentOrder(12, "2026-11-27T14:03:00Z");
        OrderItem delivered = kdsItem(305, ItemStatus.DELIVERED, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        when(customerOrderRepository.findByStatusIn(List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(mutableOrders(orderA));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(delivered));

        List<KdsNotificationResponse> notifications = kdsService.getNotifications();

        assertTrue(notifications.isEmpty(), "un ítem DELIVERED ya no notifica (§4.3.2)");
    }

    @Test
    @DisplayName("KDS-13: comanda OPEN tras reversión con item READY sí aparece en notificaciones")
    void testNotificationForOpenOrderAfterReversal() {
        CustomerOrder reversed = openOrder(12, "2026-11-27T14:03:00Z");
        OrderItem ready = kdsItem(305, ItemStatus.READY, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        when(customerOrderRepository.findByStatusIn(List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(mutableOrders(reversed));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(ready));

        List<KdsNotificationResponse> notifications = kdsService.getNotifications();

        assertEquals(1, notifications.size(), "la comanda OPEN conserva su sentAt previo (§4.3.2 nota)");
        assertEquals(12, notifications.get(0).orderId());
        assertEquals(1, notifications.get(0).readyItemsCount());
    }

    @Test
    @DisplayName("KDS-14: notificaciones ordenadas por sentAt ASC (desempate orderId ASC)")
    void testNotificationsOrderedBySentAtThenOrderId() {
        CustomerOrder late = sentOrder(12, "2026-11-27T14:05:00Z");
        CustomerOrder early = sentOrder(30, "2026-11-27T14:03:00Z");
        OrderItem readyA = kdsItem(305, ItemStatus.READY, "Cocina", "2026-11-27T14:02:30Z", "Pasta Carbonara");
        OrderItem readyB = kdsItem(306, ItemStatus.READY, "Cocina", "2026-11-27T14:02:31Z", "Tequeños");
        when(customerOrderRepository.findByStatusIn(List.of(OrderStatus.OPEN, OrderStatus.SENT)))
                .thenReturn(mutableOrders(late, early));
        when(orderItemRepository.findByOrderId(12)).thenReturn(List.of(readyA));
        when(orderItemRepository.findByOrderId(30)).thenReturn(List.of(readyB));

        List<KdsNotificationResponse> notifications = kdsService.getNotifications();

        assertEquals(2, notifications.size());
        assertEquals(30, notifications.get(0).orderId(), "la transmisión más antigua primero");
        assertEquals(12, notifications.get(1).orderId());
    }
}
