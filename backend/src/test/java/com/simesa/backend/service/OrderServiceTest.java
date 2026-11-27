package com.simesa.backend.service;

import com.simesa.backend.dto.ModifierRequest;
import com.simesa.backend.dto.OrderItemRequest;
import com.simesa.backend.dto.OrderItemResponse;
import com.simesa.backend.dto.OrderItemUpdateRequest;
import com.simesa.backend.dto.OrderMergeRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderStatusUpdateRequest;
import com.simesa.backend.dto.OrderTransferRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.SupplyReservation;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.InventoryAdjustmentRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.SupplyReservationRepository;
import com.simesa.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para OrderService (RF-13, RF-15, RF-16, RF-17, CH-M03-03 a CH-M03-07).
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private DiningTableRepository diningTableRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ItemModifierRepository itemModifierRepository;

    @Mock
    private ProductService productService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProductRepository productRepository;

    // (M4) Dependencias nuevas del constructor 11-args de OrderService: sin estos mocks
    // Mockito inyectaría null y los hooks de transmisión/deducción/merma romperían con NPE.
    @Mock
    private SupplyRepository supplyRepository;

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private SupplyReservationRepository supplyReservationRepository;

    @Mock
    private InventoryAdjustmentRepository inventoryAdjustmentRepository;

    @InjectMocks
    private OrderService orderService;

    private User waiter;
    private Sector sector;
    private DiningTable table;
    private DiningTable targetTable;
    private CustomerOrder order;
    private Product product;
    private OrderItem item;

    @BeforeEach
    void setUp() {
        waiter = new User();
        waiter.setId(5);
        waiter.setFullName("Juan Perez");
        waiter.setRole(new Role("waiter", "Mesonero"));
        waiter.setIsActive(true);
        sector = new Sector("Salon Principal");
        sector.setId(1);
        table = new DiningTable();
        table.setId(10);
        table.setSector(sector);
        table.setNumberIdentifier("M-01");
        table.setStatus(TableStatus.AVAILABLE);
        table.setIsActive(true);
        targetTable = new DiningTable();
        targetTable.setId(11);
        targetTable.setSector(sector);
        targetTable.setNumberIdentifier("M-02");
        targetTable.setStatus(TableStatus.AVAILABLE);
        targetTable.setIsActive(true);
        order = new CustomerOrder();
        order.setId(100);
        order.setClientUuid(UUID.randomUUID());
        order.setTable(table);
        order.setUser(waiter);
        order.setDinersCount(2);
        order.setStatus(OrderStatus.OPEN);
        product = new Product();
        product.setId(20);
        product.setName("Cerveza");
        product.setBasePrice(new BigDecimal("10.00"));
        product.setDestinationArea("Cocina");
        product.setIsActive(true);
        item = new OrderItem();
        item.setId(300);
        item.setClientUuid(UUID.randomUUID());
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("10.00"));
        item.setStatus(ItemStatus.PENDING);
    }

    @Test
    @DisplayName("CH-M03-03: Abrir comanda ocupa la mesa")
    void testOpenOrderSuccess() {
        OrderRequest request = new OrderRequest(order.getClientUuid(), 10, null, 2, "Cliente", "V-123");
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(customerOrderRepository.findByClientUuid(order.getClientUuid())).thenReturn(Optional.empty());
        when(diningTableRepository.findByIdForUpdate(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(10), anyList())).thenReturn(false);
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderService.OpenOrderResult result = orderService.openOrder(request, 5, "waiter");

        assertTrue(result.created());
        assertEquals(OrderStatus.OPEN, result.orderResponse().status());
        assertEquals(10, result.orderResponse().tableId());
        assertEquals(TableStatus.OCCUPIED, table.getStatus());
        verify(diningTableRepository).save(table);
    }

    @Test
    @DisplayName("CH-M03-08: Apertura con clientUuid repetido hace replay (idempotencia)")
    void testOpenOrderReplay() {
        OrderRequest request = new OrderRequest(order.getClientUuid(), 10, null, 1, null, null);
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(customerOrderRepository.findByClientUuid(order.getClientUuid())).thenReturn(Optional.of(order));

        OrderService.OpenOrderResult result = orderService.openOrder(request, 5, "waiter");

        assertFalse(result.created());
        assertEquals(100, result.orderResponse().id());
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
    }

    @Test
    @DisplayName("CH-M03-03: No abrir comanda en mesa no disponible")
    void testOpenOrderTableNotAvailable() {
        table.setStatus(TableStatus.RESERVED);
        OrderRequest request = new OrderRequest(null, 10, null, 2, null, null);
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(diningTableRepository.findByIdForUpdate(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.openOrder(request, 5, "waiter"));
        assertTrue(ex.getMessage().contains("disponible"));
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
    }

    @Test
    @DisplayName("CH-M03-03: No abrir comanda en mesa inactiva")
    void testOpenOrderTableInactive() {
        table.setIsActive(false);
        OrderRequest request = new OrderRequest(null, 10, null, 2, null, null);
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(diningTableRepository.findByIdForUpdate(10)).thenReturn(Optional.of(table));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.openOrder(request, 5, "waiter"));
        assertTrue(ex.getMessage().contains("inactiva"));
    }

    @Test
    @DisplayName("CH-M03-03: No abrir comanda si la mesa ya tiene una activa")
    void testOpenOrderTableWithActiveOrder() {
        OrderRequest request = new OrderRequest(null, 10, null, 2, null, null);
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(diningTableRepository.findByIdForUpdate(10)).thenReturn(Optional.of(table));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(10), anyList())).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.openOrder(request, 5, "waiter"));
        assertTrue(ex.getMessage().contains("ya tiene una comanda activa"));
    }

    @Test
    @DisplayName("CH-M03-03: Solo admin puede asignar otro mesonero")
    void testOpenOrderAssignOtherUserForbidden() {
        OrderRequest request = new OrderRequest(null, 10, 7, 2, null, null);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.openOrder(request, 5, "waiter"));
        assertTrue(ex.getMessage().contains("asignar"));
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("CH-M03-07: Transicion OPEN a SENT por el mesonero custodio")
    void testApplyStatusTransitionOpenToSent() {
        // (M4, O-62/O-63) La transmision ahora valida el stock de los items PENDING antes de
        // escribir: el producto simple del fixture tenia stockCurrent = 0 y la cantidad 2
        // provocaria el 409 nuevo. Se stubbea stock suficiente (comportamiento M4 exigido,
        // no regresion).
        product.setStockCurrent(BigDecimal.valueOf(10));
        // (Fix seguridad H2) applyStatusTransition lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        assertEquals(1, response.items().size());
        // (M4) sentAt sellado por el servidor al transmitir (O-77)
        assertNotNull(response.sentAt());
    }

    @Test
    @DisplayName("CH-M03-07: Transicion no contemplada en la matriz responde 409")
    void testApplyStatusTransitionNotAllowed() {
        // (Fix seguridad H2) bloqueo pesimista de la comanda en la transición de estado.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.OPEN, null), 5, "admin"));
        assertTrue(ex.getMessage().contains("no permitida"));
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
    }

    @Test
    @DisplayName("O-33 (M5 §7.2): PATCH status con PAID derogado responde 409 con literal del cobro")
    void testApplyStatusTransitionPaidDerogated() {
        // El guard de derogación (M5 §7.2) vive en la entrada PATCH, ANTES de leer la comanda:
        // el único escritor de PAID es InvoiceService.collectPayment vía la sobrecarga por enum.

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.PAID, null), 5, "admin"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("El cobro de la comanda se realiza mediante el registro de pagos", ex.getMessage());
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
    }
    @Test
    @DisplayName("CH-M03-07: Rol sin permiso sobre la transicion responde 403")
    void testApplyStatusTransitionRoleForbidden() {
        // (Fix seguridad H2) bloqueo pesimista de la comanda en la transición de estado.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "cashier"));
        assertTrue(ex.getMessage().contains("permiso"));
    }

    @Test
    @DisplayName("CH-M03-07: Anular comanda exige motivo")
    void testApplyStatusTransitionCancelWithoutReason() {
        // (Fix seguridad H2) bloqueo pesimista de la comanda en la transición de estado.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.CANCELLED, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("motivo"));
    }

    @Test
    @DisplayName("CH-M03-07: Precuenta con items pendientes responde 409")
    void testApplyStatusTransitionPrebillWithPendingItems() {
        order.setStatus(OrderStatus.SENT);
        // (Fix seguridad H2) bloqueo pesimista de la comanda en la transición de estado.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.PREBILL, null), 5, "cashier"));
        assertTrue(ex.getMessage().contains("pendientes"));
    }

    @Test
    @DisplayName("CH-M03-06: Agregar item toma snapshot de precio y area del producto")
    void testAddItemSuccess() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(20)).thenReturn(Optional.of(product));
        when(productService.isProductAvailable(20, 2)).thenReturn(true);
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItemResponse response = orderService.addItem(100,
                new OrderItemRequest(null, 20, 2, null, null, "Sin hielo", null), 5, "waiter");

        assertEquals(2, response.quantity());
        assertEquals(0, new BigDecimal("10.00").compareTo(response.unitPrice()));
        assertEquals(ItemStatus.PENDING, response.status());
        assertEquals("Cocina", response.destinationArea());
        assertEquals("Sin hielo", response.notes());
    }

    @Test
    @DisplayName("CH-M03-06: Item con clientUuid repetido hace replay (idempotencia)")
    void testAddItemReplay() {
        OrderItemRequest request = new OrderItemRequest(item.getClientUuid(), 20, 2, null, null, null, null);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(20)).thenReturn(Optional.of(product));
        when(orderItemRepository.findByOrderIdAndClientUuid(100, item.getClientUuid()))
                .thenReturn(List.of(item));

        OrderItemResponse response = orderService.addItem(100, request, 5, "waiter");

        assertEquals(300, response.id());
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verify(productService, never()).isProductAvailable(anyInt(), anyInt());
    }

    @Test
    @DisplayName("CH-M03-06: Stock insuficiente responde 409")
    void testAddItemInsufficientStock() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(20)).thenReturn(Optional.of(product));
        when(productService.isProductAvailable(20, 2)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.addItem(100,
                new OrderItemRequest(null, 20, 2, null, null, null, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("Stock insuficiente"));
        verify(orderItemRepository, never()).save(any(OrderItem.class));
    }

    @Test
    @DisplayName("CH-M03-06: No modificar items en precuenta")
    void testAddItemOrderNotEditable() {
        order.setStatus(OrderStatus.PREBILL);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.addItem(100,
                new OrderItemRequest(null, 20, 2, null, null, null, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("no admite modificaciones"));
        verifyNoInteractions(productRepository);
    }

    @Test
    @DisplayName("CH-M03-06: Producto inactivo responde 409")
    void testAddItemProductInactive() {
        product.setIsActive(false);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(20)).thenReturn(Optional.of(product));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.addItem(100,
                new OrderItemRequest(null, 20, 2, null, null, null, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("inactivo"));
    }

    @Test
    @DisplayName("CH-M03-07: Actualizar notas de un item")
    void testUpdateItemNotes() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, "Sin cebolla", null, null, null, null), 5, "waiter");

        assertEquals("Sin cebolla", response.notes());
    }

    @Test
    @DisplayName("CH-M03-07: Anular item pendiente no genera merma")
    void testCancelItemPending() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItemResponse response = orderService.cancelItem(100, 300, "Cliente lo rechazo", null, 5, "waiter");

        assertEquals(ItemStatus.CANCELLED, response.status());
        assertEquals(Boolean.FALSE, response.isWaste());
        assertEquals(0, BigDecimal.ZERO.compareTo(response.wasteQuantity()));
        assertNull(response.authorizedByUserId());
    }

    @Test
    @DisplayName("CH-M03-07: Anular item en preparacion exige motivo")
    void testCancelItemMermaWithoutReason() {
        item.setStatus(ItemStatus.READY);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));

        ApiException ex = assertThrows(ApiException.class,
                () -> orderService.cancelItem(100, 300, null, null, 5, "waiter"));
        assertTrue(ex.getMessage().contains("motivo"));
    }

    @Test
    @DisplayName("CH-M03-07: Anular item en preparacion registra merma con autorizacion admin")
    void testCancelItemMermaWithAuthorization() {
        item.setStatus(ItemStatus.READY);
        User admin = new User();
        admin.setId(9);
        admin.setRole(new Role("admin", "Administrador"));
        admin.setIsActive(true);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(userRepository.findById(9)).thenReturn(Optional.of(admin));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderItemResponse response = orderService.cancelItem(100, 300, "Error del mesonero", 9, 5, "waiter");

        assertEquals(Boolean.TRUE, response.isWaste());
        assertEquals(0, BigDecimal.valueOf(2).compareTo(response.wasteQuantity()));
        assertEquals(9, response.authorizedByUserId());
    }

    @Test
    @DisplayName("CH-M03-05: Traslado libera la mesa origen y ocupa la destino")
    void testTransferOrderSuccess() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(targetTable));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(11), anyList())).thenReturn(false);
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diningTableRepository.save(any(DiningTable.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.transferOrder(100, new OrderTransferRequest(11, null), 5, "waiter");

        assertEquals(11, response.tableId());
        assertEquals(TableStatus.AVAILABLE, table.getStatus());
        assertEquals(TableStatus.OCCUPIED, targetTable.getStatus());
    }

    @Test
    @DisplayName("CH-M03-05: Traslado a mesa no disponible responde 409")
    void testTransferOrderTargetNotAvailable() {
        targetTable.setStatus(TableStatus.OCCUPIED);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(targetTable));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.transferOrder(100,
                new OrderTransferRequest(11, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("disponible"));
    }

    @Test
    @DisplayName("CH-M03-05: Traslado a mesa con comanda activa responde 409")
    void testTransferOrderTargetWithActiveOrder() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(diningTableRepository.findById(11)).thenReturn(Optional.of(targetTable));
        when(customerOrderRepository.existsByTableIdAndStatusIn(eq(11), anyList())).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.transferOrder(100,
                new OrderTransferRequest(11, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("ya tiene una comanda activa"));
    }

    @Test
    @DisplayName("CH-M03-05: Fusion reasigna items, anula origen y suma comensales")
    void testMergeOrdersSuccess() {
        CustomerOrder source = new CustomerOrder();
        source.setId(90);
        source.setClientUuid(UUID.randomUUID());
        source.setTable(targetTable);
        source.setUser(waiter);
        source.setDinersCount(2);
        source.setStatus(OrderStatus.OPEN);
        order.setDinersCount(3);
        item.setOrder(order);
        OrderItem sourceItem = new OrderItem();
        sourceItem.setId(310);
        sourceItem.setClientUuid(UUID.randomUUID());
        sourceItem.setOrder(source);
        sourceItem.setProduct(product);
        sourceItem.setQuantity(1);
        sourceItem.setUnitPrice(BigDecimal.TEN);
        sourceItem.setStatus(ItemStatus.PENDING);
        when(customerOrderRepository.findById(90)).thenReturn(Optional.of(source));
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(90)).thenReturn(List.of(sourceItem));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.mergeOrders(100, new OrderMergeRequest(90), 5, "admin");

        assertEquals(100, response.id());
        assertEquals(5, response.dinersCount());
        assertEquals(OrderStatus.CANCELLED, source.getStatus());
        assertEquals(TableStatus.AVAILABLE, table.getStatus());
        verify(orderItemRepository).save(sourceItem);
    }

    @Test
    @DisplayName("CH-M03-05: Fusion con items duplicados responde 409")
    void testMergeOrdersDuplicateItems() {
        CustomerOrder source = new CustomerOrder();
        source.setId(90);
        source.setClientUuid(UUID.randomUUID());
        source.setTable(targetTable);
        source.setUser(waiter);
        source.setStatus(OrderStatus.OPEN);
        UUID duplicated = UUID.randomUUID();
        item.setClientUuid(duplicated);
        OrderItem sourceItem = new OrderItem();
        sourceItem.setId(310);
        sourceItem.setClientUuid(duplicated);
        sourceItem.setOrder(source);
        sourceItem.setStatus(ItemStatus.PENDING);
        when(customerOrderRepository.findById(90)).thenReturn(Optional.of(source));
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(90)).thenReturn(List.of(sourceItem));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));

        ApiException ex = assertThrows(ApiException.class,
                () -> orderService.mergeOrders(100, new OrderMergeRequest(90), 5, "admin"));
        assertTrue(ex.getMessage().contains("duplicados"));
    }

    @Test
    @DisplayName("CH-M03-05: Fusion de comandas de la misma mesa responde 409")
    void testMergeOrdersSameTable() {
        CustomerOrder source = new CustomerOrder();
        source.setId(90);
        source.setClientUuid(UUID.randomUUID());
        source.setTable(table);
        source.setUser(waiter);
        source.setStatus(OrderStatus.OPEN);
        when(customerOrderRepository.findById(90)).thenReturn(Optional.of(source));
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class,
                () -> orderService.mergeOrders(100, new OrderMergeRequest(90), 5, "admin"));
        assertTrue(ex.getMessage().contains("misma mesa"));
    }

    @Test
    @DisplayName("CH-M03-07: Custodia: mesonero ajeno sin permiso")
    void testAssertCustodyWaiterNotOwner() {
        ApiException ex = assertThrows(ApiException.class,
                () -> orderService.assertCustody(order, 7, "waiter"));
        assertTrue(ex.getMessage().contains("permiso"));
    }

    @Test
    @DisplayName("CH-M03-07: Custodia: cajero solo sobre precuenta y admin exento")
    void testAssertCustodyCashierAndAdmin() {
        assertThrows(ApiException.class, () -> orderService.assertCustody(order, 5, "cashier"));
        order.setStatus(OrderStatus.PREBILL);
        assertDoesNotThrow(() -> orderService.assertCustody(order, 5, "cashier"));
        assertDoesNotThrow(() -> orderService.assertCustody(order, 9, "admin"));
    }

    // ---------------------------------------------------------------------
    // (M4) Fase 4.1 - Despacho KDS: O-50..O-79 (MODULO4_BACKEND_SPEC.md §9.1).
    // Mockito puro, sin contexto Spring, igual que las pruebas M3 de arriba.
    // ---------------------------------------------------------------------

    /** Admin activo autorizador de las rutas de merma (RF-17, M3 §4.4.5). */
    private User activeAdmin() {
        User admin = new User();
        admin.setId(9);
        admin.setFullName("Ana Admin");
        admin.setRole(new Role("admin", "Administrador"));
        admin.setIsActive(true);
        return admin;
    }

    /** Producto compuesto de fixture (deducción por línea de receta, §6.2). */
    private Product compositeProduct(Integer id, String name) {
        Product composite = new Product();
        composite.setId(id);
        composite.setName(name);
        composite.setBasePrice(new BigDecimal("150.00"));
        composite.setIsComposite(true);
        composite.setDestinationArea("Cocina");
        composite.setIsActive(true);
        return composite;
    }

    private Supply supplyWithStock(Integer id, String stock) {
        Supply supply = new Supply();
        supply.setId(id);
        supply.setName("Insumo " + id);
        supply.setStockCurrent(new BigDecimal(stock));
        return supply;
    }

    private Recipe recipeLine(Supply supply, String quantity) {
        Recipe recipe = new Recipe();
        recipe.setId(supply.getId());
        recipe.setSupply(supply);
        recipe.setQuantity(new BigDecimal(quantity));
        return recipe;
    }

    private SupplyReservation reservationRow(Supply supply, String quantity) {
        SupplyReservation row = new SupplyReservation();
        row.setSupply(supply);
        row.setQuantity(new BigDecimal(quantity));
        return row;
    }

    private OrderItem orderItem(Integer id, Product product, Integer quantity, ItemStatus status) {
        OrderItem orderItem = new OrderItem();
        orderItem.setId(id);
        orderItem.setClientUuid(UUID.randomUUID());
        orderItem.setOrder(order);
        orderItem.setProduct(product);
        orderItem.setQuantity(quantity);
        orderItem.setUnitPrice(BigDecimal.TEN);
        orderItem.setStatus(status);
        return orderItem;
    }

    @Test
    @DisplayName("O-50: kitchen PREPARING sobre item PENDING compuesto deduce stock por linea de receta y libera reservas")
    void testKitchenPreparingCompositeDeductsAndReleases() {
        // Comanda ajena: kitchen no es custodio y no pasa por assertCustody (§7.4 fila 8).
        User otherWaiter = new User();
        otherWaiter.setId(7);
        order.setUser(otherWaiter);
        order.setStatus(OrderStatus.SENT);
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "100");
        item.setProduct(pasta);
        item.setQuantity(3);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen");

        assertEquals(ItemStatus.PREPARING, response.status());
        // recipe.quantity (2) x item.quantity (3) = 6 => stockCurrent 100 - 6 = 94
        assertEquals(0, BigDecimal.valueOf(94).compareTo(queso.getStockCurrent()));
        verify(supplyRepository).save(queso);
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        verify(inventoryAdjustmentRepository, never()).save(any(InventoryAdjustment.class));
    }

    @Test
    @DisplayName("O-51: kitchen PREPARING sobre item simple deduce directo del producto, sin filas de reserva")
    void testKitchenPreparingSimpleDeductsProductStock() {
        order.setStatus(OrderStatus.SENT);
        product.setStockCurrent(BigDecimal.valueOf(10));
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen");

        assertEquals(ItemStatus.PREPARING, response.status());
        // simple: product.stockCurrent -= item.quantity (10 - 2 = 8), persistido
        assertEquals(0, BigDecimal.valueOf(8).compareTo(product.getStockCurrent()));
        verify(productRepository).save(product);
        // los simples nunca generan filas de reserva (§6.3); la liberación uniforme
        // deleteByOrderItemId es un no-op sobre cero filas.
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        verify(supplyReservationRepository, never()).save(any(SupplyReservation.class));
    }

    @Test
    @DisplayName("O-52: kitchen READY sobre item PREPARING solo cambia el estado (sin stock ni reservas)")
    void testKitchenReadyHasNoSideEffects() {
        order.setStatus(OrderStatus.SENT);
        item.setStatus(ItemStatus.PREPARING);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.READY, null, null), 8, "kitchen");

        assertEquals(ItemStatus.READY, response.status());
        // la deducción ocurre una sola vez, al iniciar la preparación (§4.4.3 regla 3)
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository,
                inventoryAdjustmentRepository);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("O-53: kitchen con status mas otro campo responde 403")
    void testKitchenWithExtraFieldsForbidden() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(3, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("El rol de cocina solo puede actualizar el estado de preparación", ex.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository);
    }

    @Test
    @DisplayName("O-54: kitchen con DELIVERED responde 403 con el mismo literal")
    void testKitchenDeliveredForbidden() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.DELIVERED, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("El rol de cocina solo puede actualizar el estado de preparación", ex.getMessage());
    }

    @Test
    @DisplayName("O-55: kitchen con CANCELLED o con campos ajenos sin status responde 403 (§7.4 filas 4 y 5)")
    void testKitchenCancelledOrAlienFieldsForbidden() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException cancelled = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.CANCELLED, null, null), 8, "kitchen"));
        assertEquals(HttpStatus.FORBIDDEN, cancelled.getStatus());
        assertEquals("El rol de cocina solo puede actualizar el estado de preparación", cancelled.getMessage());

        ApiException alienFields = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, "Otra nota", null, null, null, null), 8, "kitchen"));
        assertEquals(HttpStatus.FORBIDDEN, alienFields.getStatus());
        assertEquals("El rol de cocina solo puede actualizar el estado de preparación", alienFields.getMessage());
    }

    @Test
    @DisplayName("O-56: kitchen PREPARING sobre comanda no transmitida responde 409 (exige comanda SENT)")
    void testKitchenPreparingRequiresSentOrder() {
        order.setStatus(OrderStatus.OPEN);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La transición de despacho requiere una comanda en estado SENT", ex.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository);
    }

    @Test
    @DisplayName("O-57: kitchen PREPARING sobre item READY responde 409 de transicion invalida")
    void testKitchenPreparingOnReadyItemRejected() {
        order.setStatus(OrderStatus.SENT);
        item.setStatus(ItemStatus.READY);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Transición de estado no permitida: READY → PREPARING", ex.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository);
    }

    @Test
    @DisplayName("O-58: kitchen READY sobre item PENDING responde 409 de transicion invalida")
    void testKitchenReadyOnPendingItemRejected() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.READY, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Transición de estado no permitida: PENDING → READY", ex.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository);
    }

    @Test
    @DisplayName("O-59: waiter con PREPARING/READY responde 409 con el literal M4 «Transición reservada al área de cocina»")
    void testWaiterDispatchTransitionReservedToKitchen() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));

        ApiException preparing = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 5, "waiter"));
        assertEquals(HttpStatus.CONFLICT, preparing.getStatus());
        // Literal M4 actualizado (antes «Transición reservada al Módulo 4», §11.18)
        assertEquals("Transición reservada al área de cocina", preparing.getMessage());

        ApiException ready = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.READY, null, null), 5, "waiter"));
        assertEquals(HttpStatus.CONFLICT, ready.getStatus());
        assertEquals("Transición reservada al área de cocina", ready.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository);
    }

    @Test
    @DisplayName("O-60: admin mezclando status de despacho con otros campos responde 400")
    void testAdminDispatchWithMixedFieldsBadRequest() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(3, null, null, ItemStatus.PREPARING, null, null), 9, "admin"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La transición de despacho solo admite el campo status", ex.getMessage());
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository);
    }

    @Test
    @DisplayName("O-61: admin con solo status sobre comanda ajena deduce y libera igual que kitchen (exento de custodia)")
    void testAdminDispatchOnForeignOrderDeductsAndReleases() {
        User otherWaiter = new User();
        otherWaiter.setId(7);
        order.setUser(otherWaiter);
        order.setStatus(OrderStatus.SENT);
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "50");
        item.setProduct(pasta);
        item.setQuantity(2);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        // (Fix seguridad H1-b) la rama admin-despacho relee el ítem con bloqueo pesimista
        // tras la lectura general: ambas devuelven la misma instancia de prueba.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 9, "admin");

        assertEquals(ItemStatus.PREPARING, response.status());
        assertEquals(0, BigDecimal.valueOf(46).compareTo(queso.getStockCurrent()));
        verify(supplyRepository).save(queso);
        verify(supplyReservationRepository).deleteByOrderItemId(300);
    }

    @Test
    @DisplayName("O-62: OPEN→SENT compuesto crea reservas por linea de receta y sella sentAt UTC")
    void testTransmissionCompositeCreatesReservationsAndStampsSentAt() {
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "100");
        Supply crema = supplyWithStock(42, "50");
        item.setProduct(pasta);
        item.setQuantity(2);
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(productService.isProductAvailable(21, 2, 300)).thenReturn(true);
        when(recipeRepository.findByProductId(21))
                .thenReturn(List.of(recipeLine(queso, "2"), recipeLine(crema, "0.5")));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        assertNotNull(response.sentAt());
        assertEquals(ZoneOffset.UTC, response.sentAt().getOffset());
        // Sello persistido en la misma transacción (§2.4)
        ArgumentCaptor<CustomerOrder> orderCaptor = ArgumentCaptor.forClass(CustomerOrder.class);
        verify(customerOrderRepository).save(orderCaptor.capture());
        assertEquals(OrderStatus.SENT, orderCaptor.getValue().getStatus());
        assertNotNull(orderCaptor.getValue().getSentAt());
        // Reservas: quantity = recipe.quantity x item.quantity, una fila por linea (§4.4.1 regla 3)
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        ArgumentCaptor<SupplyReservation> reservationCaptor = ArgumentCaptor.forClass(SupplyReservation.class);
        verify(supplyReservationRepository, times(2)).save(reservationCaptor.capture());
        List<SupplyReservation> rows = reservationCaptor.getAllValues();
        assertEquals(queso.getId(), rows.get(0).getSupply().getId());
        assertEquals(0, new BigDecimal("4").compareTo(rows.get(0).getQuantity()));
        assertEquals(crema.getId(), rows.get(1).getSupply().getId());
        assertEquals(0, new BigDecimal("1").compareTo(rows.get(1).getQuantity()));
        assertEquals("SYNCED", rows.get(0).getSyncStatus());
        assertEquals(item.getId(), rows.get(0).getOrderItem().getId());
    }

    @Test
    @DisplayName("O-63: OPEN→SENT con item simple no genera reservas y valida stockCurrent >= quantity")
    void testTransmissionSimpleNoReservations() {
        product.setStockCurrent(BigDecimal.valueOf(10));
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        assertNotNull(response.sentAt());
        verifyNoInteractions(supplyReservationRepository);
        verifyNoInteractions(productService);
        verifyNoInteractions(recipeRepository);
    }

    @Test
    @DisplayName("O-64: OPEN→SENT con stock insuficiente responde 409 sin escritura parcial")
    void testTransmissionInsufficientStockWritesNothing() {
        product.setStockCurrent(BigDecimal.ZERO);
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Stock insuficiente para el producto Cerveza", ex.getMessage());
        // nada escrito: estado OPEN, sentAt null, cero filas de reserva (§4.4.1 regla 2)
        assertEquals(OrderStatus.OPEN, order.getStatus());
        assertNull(order.getSentAt());
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
        verifyNoInteractions(supplyReservationRepository);
    }

    @Test
    @DisplayName("O-65: OPEN→SENT con fallo en el 2.º item responde 409 y no escribe nada en total")
    void testTransmissionSecondItemFailureWritesNoRows() {
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Product refresco = new Product();
        refresco.setId(22);
        refresco.setName("Refresco");
        refresco.setIsComposite(false);
        refresco.setStockCurrent(BigDecimal.ONE);
        refresco.setIsActive(true);
        OrderItem first = orderItem(301, pasta, 2, ItemStatus.PENDING);
        OrderItem second = orderItem(302, refresco, 2, ItemStatus.PENDING);
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(second, first));
        when(productService.isProductAvailable(21, 2, 301)).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        // los ítems se evalúan por id ASC ⇒ el mensaje nombra al 2.º (id 302), determinista
        assertEquals("Stock insuficiente para el producto Refresco", ex.getMessage());
        // se valida TODO antes de insertar: ni comanda ni una sola fila de reserva
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
        verifyNoInteractions(supplyReservationRepository);
    }

    @Test
    @DisplayName("O-66: OPEN→SENT excluye las filas propias del item al revalidar (idempotencia de la formula)")
    void testTransmissionExcludesOwnReservationRows() {
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "100");
        item.setProduct(pasta);
        item.setQuantity(3);
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(productService.isProductAvailable(21, 3, 300)).thenReturn(true);
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        // la revalidación usa la sobrecarga con exclusión del propio ítem (§6.3/§11.19)
        verify(productService).isProductAvailable(21, 3, 300);
        verify(productService, never()).isProductAvailable(anyInt(), anyInt());
        // las reservas se recrean completas por ítem: se liberan las previas antes de insertar (I-03)
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        ArgumentCaptor<SupplyReservation> reservationCaptor = ArgumentCaptor.forClass(SupplyReservation.class);
        verify(supplyReservationRepository, times(1)).save(reservationCaptor.capture());
        assertEquals(0, new BigDecimal("6").compareTo(reservationCaptor.getValue().getQuantity()));
    }

    @Test
    @DisplayName("O-67: OPEN→SENT tras reversión no valida ni reserva los items READY/DELIVERED supervivientes")
    void testTransmissionSkipsNonPendingItemsOnResend() {
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "100");
        OrderItem pending = orderItem(301, pasta, 2, ItemStatus.PENDING);
        OrderItem ready = orderItem(302, product, 1, ItemStatus.READY);
        OrderItem delivered = orderItem(303, product, 1, ItemStatus.DELIVERED);
        // (Fix seguridad H2) la transmisión lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(pending, ready, delivered));
        when(productService.isProductAvailable(21, 2, 301)).thenReturn(true);
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(301)).thenReturn(List.of());

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        // solo el ítem PENDING se valida y se reserva (§11.6)
        verify(productService, times(1)).isProductAvailable(anyInt(), anyInt(), anyInt());
        verify(productService).isProductAvailable(21, 2, 301);
        verify(supplyReservationRepository).deleteByOrderItemId(301);
        verify(supplyReservationRepository, never()).deleteByOrderItemId(302);
        verify(supplyReservationRepository, never()).deleteByOrderItemId(303);
        verify(supplyReservationRepository, times(1)).save(any(SupplyReservation.class));
    }

    @Test
    @DisplayName("O-68: SENT→CANCELLED libera todas las reservas del pedido y no genera filas de merma")
    void testOrderCancellationReleasesAllReservations() {
        order.setStatus(OrderStatus.SENT);
        // (Fix seguridad H2) la transición de estado lee la comanda con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.CANCELLED, "Cliente se retiró"), 5, "waiter");

        assertEquals(OrderStatus.CANCELLED, response.status());
        verify(supplyReservationRepository).deleteByOrderId(100);
        // la anulación de comanda no genera merma automática (§7.2 / §11.20)
        verifyNoInteractions(inventoryAdjustmentRepository);
    }

    @Test
    @DisplayName("O-69: cancelItem sobre item PENDING de comanda SENT libera sus reservas sin merma")
    void testCancelPendingItemReleasesReservationsWithoutWaste() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.cancelItem(100, 300, "Cliente lo rechazó", null, 5, "waiter");

        assertEquals(ItemStatus.CANCELLED, response.status());
        assertEquals(Boolean.FALSE, response.isWaste());
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        verifyNoInteractions(inventoryAdjustmentRepository);
    }

    @Test
    @DisplayName("O-70: cancelItem sobre item PREPARING materializa merma por linea de receta sin doble descuento")
    void testCancelPreparingItemRecordsWasteAdjustments() {
        item.setStatus(ItemStatus.PREPARING);
        item.setProduct(compositeProduct(21, "Pasta Carbonara"));
        item.setQuantity(3);
        order.setStatus(OrderStatus.SENT);
        User admin = activeAdmin();
        Supply queso = supplyWithStock(41, "94");
        Supply crema = supplyWithStock(42, "48.5");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(userRepository.findById(9)).thenReturn(Optional.of(admin));
        when(recipeRepository.findByProductId(21))
                .thenReturn(List.of(recipeLine(queso, "2"), recipeLine(crema, "0.5")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.cancelItem(100, 300, "Se quemó en cocina", 9, 5, "waiter");

        assertEquals(ItemStatus.CANCELLED, response.status());
        assertEquals(Boolean.TRUE, response.isWaste());
        assertEquals(9, response.authorizedByUserId());
        // una fila de auditoría pura por línea de receta: negative / Merma / authorizedByUser
        ArgumentCaptor<InventoryAdjustment> adjustmentCaptor = ArgumentCaptor.forClass(InventoryAdjustment.class);
        verify(inventoryAdjustmentRepository, times(2)).save(adjustmentCaptor.capture());
        List<InventoryAdjustment> adjustments = adjustmentCaptor.getAllValues();
        assertEquals(queso.getId(), adjustments.get(0).getSupply().getId());
        assertEquals(0, new BigDecimal("6").compareTo(adjustments.get(0).getQuantity()));
        assertEquals(crema.getId(), adjustments.get(1).getSupply().getId());
        assertEquals(0, new BigDecimal("1.5").compareTo(adjustments.get(1).getQuantity()));
        assertEquals("negative", adjustments.get(0).getAdjustmentType());
        assertEquals("Merma", adjustments.get(0).getReason());
        assertEquals(admin.getId(), adjustments.get(0).getUser().getId());
        assertEquals("SYNCED", adjustments.get(0).getSyncStatus());
        // sin doble descuento: los insumos ya se dedujeron al PREPARING (§11.8)
        verifyNoInteractions(supplyRepository);
        verify(productRepository, never()).save(any(Product.class));
        verifyNoInteractions(supplyReservationRepository);
        // guard estructural §11.8 regla b: la merma jamás pasa por InventoryAdjustmentService
        // (que además descontaría stock); OrderService solo conoce el repositorio.
        for (Field field : OrderService.class.getDeclaredFields()) {
            assertNotEquals(InventoryAdjustmentService.class, field.getType(),
                    "La merma debe escribirse vía InventoryAdjustmentRepository, nunca vía InventoryAdjustmentService");
        }
    }

    @Test
    @DisplayName("O-71: disminucion de item READY (3→2) materializa merma por delta sin descuento adicional")
    void testDecreaseReadyItemRecordsWasteForDelta() {
        item.setStatus(ItemStatus.READY);
        item.setProduct(compositeProduct(21, "Pasta Carbonara"));
        item.setQuantity(3);
        order.setStatus(OrderStatus.SENT);
        User admin = activeAdmin();
        Supply queso = supplyWithStock(41, "94");
        Supply crema = supplyWithStock(42, "48.5");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));
        when(userRepository.findById(9)).thenReturn(Optional.of(admin));
        when(recipeRepository.findByProductId(21))
                .thenReturn(List.of(recipeLine(queso, "2"), recipeLine(crema, "0.5")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(2, null, null, null, "Cliente redujo el pedido", 9), 5, "waiter");

        assertEquals(2, response.quantity());
        assertEquals(Boolean.TRUE, response.isWaste());
        assertEquals(0, BigDecimal.ONE.compareTo(response.wasteQuantity()));
        assertEquals(9, response.authorizedByUserId());
        // filas por delta (cantidad anterior − nueva = 1): recipe.quantity x 1 (§4.4.5)
        ArgumentCaptor<InventoryAdjustment> adjustmentCaptor = ArgumentCaptor.forClass(InventoryAdjustment.class);
        verify(inventoryAdjustmentRepository, times(2)).save(adjustmentCaptor.capture());
        List<InventoryAdjustment> adjustments = adjustmentCaptor.getAllValues();
        assertEquals(0, new BigDecimal("2").compareTo(adjustments.get(0).getQuantity()));
        assertEquals(0, new BigDecimal("0.5").compareTo(adjustments.get(1).getQuantity()));
        assertEquals("negative", adjustments.get(0).getAdjustmentType());
        assertEquals("Merma", adjustments.get(0).getReason());
        assertEquals(admin.getId(), adjustments.get(0).getUser().getId());
        // auditoría pura: sin decremento adicional de stock
        verifyNoInteractions(supplyRepository);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("O-72: aumento de item PENDING con reservas (2→3) valida con exclusion propia y recalcula filas")
    void testIncreasePendingItemWithReservationsRecalculates() {
        item.setProduct(compositeProduct(21, "Pasta Carbonara"));
        item.setQuantity(2);
        order.setStatus(OrderStatus.SENT);
        Supply queso = supplyWithStock(41, "100");
        Supply crema = supplyWithStock(42, "50");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(supplyReservationRepository.findByOrderItemId(300))
                .thenReturn(List.of(reservationRow(queso, "4")));
        when(productService.isProductAvailable(21, 3, 300)).thenReturn(true);
        when(recipeRepository.findByProductId(21))
                .thenReturn(List.of(recipeLine(queso, "2"), recipeLine(crema, "0.5")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(3, null, null, null, null, null), 5, "waiter");

        assertEquals(3, response.quantity());
        // validación con exclusión de las filas propias (idempotencia, §6.3)
        verify(productService).isProductAvailable(21, 3, 300);
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        ArgumentCaptor<SupplyReservation> reservationCaptor = ArgumentCaptor.forClass(SupplyReservation.class);
        verify(supplyReservationRepository, times(2)).save(reservationCaptor.capture());
        List<SupplyReservation> rows = reservationCaptor.getAllValues();
        assertEquals(0, new BigDecimal("6").compareTo(rows.get(0).getQuantity()));
        assertEquals(0, new BigDecimal("1.5").compareTo(rows.get(1).getQuantity()));
    }

    @Test
    @DisplayName("O-72 (sin stock): el aumento con reservas insuficientes responde 409 sin escritura")
    void testIncreasePendingItemWithReservationsInsufficientStock() {
        item.setProduct(compositeProduct(21, "Pasta Carbonara"));
        item.setQuantity(2);
        order.setStatus(OrderStatus.SENT);
        Supply queso = supplyWithStock(41, "100");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(supplyReservationRepository.findByOrderItemId(300))
                .thenReturn(List.of(reservationRow(queso, "4")));
        when(productService.isProductAvailable(21, 3, 300)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(3, null, null, null, null, null), 5, "waiter"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Stock insuficiente para el producto Pasta Carbonara", ex.getMessage());
        // 409 sin escritura: ni el ítem ni una fila recalculada llegan al repositorio
        // (la mutación en memoria se descarta con el rollback de la transacción).
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verify(supplyReservationRepository, never()).save(any(SupplyReservation.class));
        verify(supplyReservationRepository, never()).deleteByOrderItemId(300);
    }

    @Test
    @DisplayName("O-73: disminucion de item PENDING con reservas (3→2) recalcula filas sin validacion")
    void testDecreasePendingItemWithReservationsRecalculatesWithoutValidation() {
        item.setProduct(compositeProduct(21, "Pasta Carbonara"));
        item.setQuantity(3);
        order.setStatus(OrderStatus.SENT);
        Supply queso = supplyWithStock(41, "100");
        Supply crema = supplyWithStock(42, "50");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(supplyReservationRepository.findByOrderItemId(300))
                .thenReturn(List.of(reservationRow(queso, "6")));
        when(recipeRepository.findByProductId(21))
                .thenReturn(List.of(recipeLine(queso, "2"), recipeLine(crema, "0.5")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(2, null, null, null, null, null), 5, "waiter");

        assertEquals(2, response.quantity());
        assertEquals(Boolean.FALSE, response.isWaste());
        // la demanda nunca sube: sin validación de disponibilidad (§4.4.5)
        verify(productService, never()).isProductAvailable(anyInt(), anyInt(), anyInt());
        verify(productService, never()).isProductAvailable(anyInt(), anyInt());
        verify(supplyReservationRepository).deleteByOrderItemId(300);
        ArgumentCaptor<SupplyReservation> reservationCaptor = ArgumentCaptor.forClass(SupplyReservation.class);
        verify(supplyReservationRepository, times(2)).save(reservationCaptor.capture());
        List<SupplyReservation> rows = reservationCaptor.getAllValues();
        assertEquals(0, new BigDecimal("4").compareTo(rows.get(0).getQuantity()));
        assertEquals(0, new BigDecimal("1").compareTo(rows.get(1).getQuantity()));
    }

    @Test
    @DisplayName("O-74: addItem sobre comanda SENT crea las reservas del item nuevo")
    void testAddItemOnSentOrderCreatesReservations() {
        order.setStatus(OrderStatus.SENT);
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "100");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(21)).thenReturn(Optional.of(pasta));
        when(productService.isProductAvailable(21, 2)).thenReturn(true);
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> {
            OrderItem saved = inv.getArgument(0);
            saved.setId(999);
            return saved;
        });
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(itemModifierRepository.findByOrderItemId(999)).thenReturn(List.of());

        OrderItemResponse response = orderService.addItem(100,
                new OrderItemRequest(null, 21, 2, null, null, null, null), 5, "waiter");

        assertEquals(ItemStatus.PENDING, response.status());
        verify(supplyReservationRepository).deleteByOrderItemId(999);
        ArgumentCaptor<SupplyReservation> reservationCaptor = ArgumentCaptor.forClass(SupplyReservation.class);
        verify(supplyReservationRepository, times(1)).save(reservationCaptor.capture());
        assertEquals(0, new BigDecimal("4").compareTo(reservationCaptor.getValue().getQuantity()));
        assertEquals(999, reservationCaptor.getValue().getOrderItem().getId());
    }

    @Test
    @DisplayName("O-75: addItem sobre comanda SENT sin stock (por reservas de otra orden) responde 409")
    void testAddItemOnSentOrderInsufficientStock() {
        order.setStatus(OrderStatus.SENT);
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(21)).thenReturn(Optional.of(pasta));
        // isProductAvailable ya descuenta las reservas activas (§6.3)
        when(productService.isProductAvailable(21, 2)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.addItem(100,
                new OrderItemRequest(null, 21, 2, null, null, null, null), 5, "waiter"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Stock insuficiente para el producto Pasta Carbonara", ex.getMessage());
        verify(orderItemRepository, never()).save(any(OrderItem.class));
    }

    @Test
    @DisplayName("O-76: addItem sobre comanda OPEN no crea reservas (comportamiento M3)")
    void testAddItemOnOpenOrderCreatesNoReservations() {
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(productRepository.findById(21)).thenReturn(Optional.of(pasta));
        when(productService.isProductAvailable(21, 2)).thenReturn(true);
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(any())).thenReturn(List.of());

        OrderItemResponse response = orderService.addItem(100,
                new OrderItemRequest(null, 21, 2, null, null, null, null), 5, "waiter");

        assertEquals(ItemStatus.PENDING, response.status());
        verifyNoInteractions(supplyReservationRepository);
    }

    @Test
    @DisplayName("O-77: sentAt es null antes de transmitir y queda ISO-8601 UTC tras OPEN→SENT")
    void testSentAtNullBeforeTransmissionAndIsoAfter() {
        product.setStockCurrent(BigDecimal.valueOf(10));
        // getOrder mantiene la lectura general; applyStatusTransition usa el bloqueo H2.
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderResponse before = orderService.getOrder(100);
        assertNull(before.sentAt(), "la comanda no transmitida no tiene sello sentAt");

        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        OrderResponse after = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertNotNull(after.sentAt());
        assertEquals(ZoneOffset.UTC, after.sentAt().getOffset());
        assertTrue(after.sentAt().toString().endsWith("Z"), "ISO-8601 con sufijo Z (§4.5.1)");
    }

    @Test
    @DisplayName("O-78: la deducción al PREPARING se permite con stock justo o insuficiente (RN-05, saldo negativo transitorio)")
    void testKitchenPreparingAllowsTransientNegativeStock() {
        order.setStatus(OrderStatus.SENT);
        Product pasta = compositeProduct(21, "Pasta Carbonara");
        Supply queso = supplyWithStock(41, "3"); // insuficiente para 2 x 2 = 4
        item.setProduct(pasta);
        item.setQuantity(2);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        // (Fix seguridad H1) la ruta kitchen lee el ítem con bloqueo pesimista.
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(queso, "2")));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null), 8, "kitchen");

        assertEquals(ItemStatus.PREPARING, response.status());
        // deducción incondicional: sin 409, saldo negativo transitorio (§7.4 nota)
        assertEquals(0, BigDecimal.valueOf(-1).compareTo(queso.getStockCurrent()));
        verify(supplyRepository).save(queso);
    }

    @Test
    @DisplayName("O-79: reenvío tras PREBILL→OPEN re-sella sentAt al nuevo instante (FIFO = última transmisión)")
    void testResendAfterReversalRestampsSentAt() {
        OffsetDateTime previousTransmission = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);
        order.setStatus(OrderStatus.PREBILL);
        order.setSentAt(previousTransmission);
        item.setStatus(ItemStatus.READY); // superviviente: no se revalida ni se reserva
        // (Fix seguridad H2) ambas transiciones (reversión y reenvío) leen con bloqueo pesimista.
        when(customerOrderRepository.findByIdForUpdate(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        // Reversión PREBILL→OPEN: no re-sella (§2.4 tabla)
        OrderResponse reversed = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.OPEN, null), 9, "admin");
        assertEquals(OrderStatus.OPEN, reversed.status());
        assertEquals(previousTransmission, order.getSentAt());

        // Reenvío OPEN→SENT: sentAt se sella de nuevo al instante actual
        OrderResponse resent = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");
        assertEquals(OrderStatus.SENT, resent.status());
        assertNotNull(resent.sentAt());
        assertTrue(resent.sentAt().isAfter(previousTransmission),
                "el FIFO usa la última transmisión (§11.16)");
        // el ítem READY no se reservó en el reenvío (§11.6)
        verifyNoInteractions(supplyReservationRepository);
    }

    // ---------------------------------------------------------------------
    // (Fixes de seguridad de la Fase 4.1) Guard de nulidad de authorizedByUserId
    // (hallazgo H3): sin él, findById(null) lanza InvalidDataAccessApiUsageException
    // y el API respondería 500; el contrato exige 400 con el literal existente.
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("H3: cancelItem con estado ≠ PENDING y authorizedByUserId ausente responde 400 (nunca findById(null))")
    void testCancelMermaWithoutAuthorizationUserIdBadRequest() {
        item.setStatus(ItemStatus.READY);
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(userRepository.findById(5)).thenReturn(Optional.of(waiter));

        ApiException ex = assertThrows(ApiException.class,
                () -> orderService.cancelItem(100, 300, "Se quemó en cocina", null, 5, "waiter"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La autorización debe corresponder a un administrador activo", ex.getMessage());
        // el guard dispara ANTES de la búsqueda del autorizador: jamás findById(null)
        verify(userRepository).findById(5);
        verify(userRepository, never()).findById(null);
        verifyNoMoreInteractions(userRepository);
        // cero filas de merma y sin escritura del ítem ni del stock
        verifyNoInteractions(inventoryAdjustmentRepository);
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verifyNoInteractions(supplyRepository, supplyReservationRepository);
    }

    @Test
    @DisplayName("H3: disminución restringida con authorizedByUserId ausente responde 400 sin tocar la merma")
    void testDecreaseRestrictedWithoutAuthorizationUserIdBadRequest() {
        item.setStatus(ItemStatus.READY);
        item.setQuantity(3);
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(2, null, null, null, "Cliente redujo el pedido", null), 5, "waiter"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La autorización debe corresponder a un administrador activo", ex.getMessage());
        // el guard dispara antes de cualquier búsqueda de autorizador o de ejecutante
        verifyNoInteractions(userRepository);
        verify(userRepository, never()).findById(null);
        // isWaste/wasteQuantity y la cantidad quedan intactos: la mutación ocurre después
        assertEquals(Boolean.FALSE, item.getIsWaste());
        assertEquals(0, BigDecimal.ZERO.compareTo(item.getWasteQuantity()));
        assertEquals(3, item.getQuantity());
        // cero filas de merma y sin escritura
        verifyNoInteractions(inventoryAdjustmentRepository);
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verifyNoInteractions(supplyRepository, supplyReservationRepository);
    }

    // ---------------------------------------------------------------------
    // (Fix auditoría C-1 / M3 §4.4.7) El centinela de presencia de modifiers
    // restaura el 400 del cuerpo vacío, elimina el borrado latente de
    // modificadores en updates parciales y endurece la matriz kitchen (C-1b).
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("C-1a: cuerpo vacío {} en updateItem responde 400 en cualquier rol (incl. kitchen)")
    void testUpdateItemEmptyBodyBadRequest() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        // rol waiter: los seis campos ausentes
        ApiException waiterEx = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, null, null, null), 5, "waiter"));
        assertEquals(HttpStatus.BAD_REQUEST, waiterEx.getStatus());
        assertEquals("Debe indicar al menos un campo a modificar", waiterEx.getMessage());

        // rol admin: mismo cuerpo, exento de custodia pero sin campos que modificar
        ApiException adminEx = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, null, null, null), 9, "admin"));
        assertEquals(HttpStatus.BAD_REQUEST, adminEx.getStatus());
        assertEquals("Debe indicar al menos un campo a modificar", adminEx.getMessage());

        // rol kitchen: la rama de cocina impone el mismo guard (§7.4)
        ApiException kitchenEx = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, null, null, null, null), 8, "kitchen"));
        assertEquals(HttpStatus.BAD_REQUEST, kitchenEx.getStatus());
        assertEquals("Debe indicar al menos un campo a modificar", kitchenEx.getMessage());

        // sin escritura alguna
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verifyNoInteractions(supplyRepository, supplyReservationRepository, inventoryAdjustmentRepository);
    }

    @Test
    @DisplayName("C-1b: update de notas sin modifiers preserva los modificadores existentes")
    void testUpdateItemNotesWithoutModifiersPreservesModifiers() {
        ItemModifier existing = new ItemModifier();
        existing.setId(1);
        existing.setModifierName("Extra queso cheddar");
        existing.setAdditionalCost(BigDecimal.ONE);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of(existing));

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, "Sin cebolla", null, null, null, null), 5, "waiter");

        assertEquals("Sin cebolla", response.notes());
        // modifiers ausente (null) = no tocar: el borrado latente del M3 quedó eliminado (fix C-1)
        verify(itemModifierRepository, never()).deleteByOrderItemId(300);
        verify(itemModifierRepository, never()).save(any(ItemModifier.class));
        assertEquals(1, response.modifiers().size());
        assertEquals("Extra queso cheddar", response.modifiers().get(0).modifierName());
    }

    @Test
    @DisplayName("C-1c: modifiers=[...] explícito borra los previos e inserta los nuevos")
    void testUpdateItemModifiersReplacedExplicitly() {
        ItemModifier replacement = new ItemModifier();
        replacement.setId(7);
        replacement.setModifierName("Doble shot");
        replacement.setAdditionalCost(BigDecimal.ZERO);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of(replacement));

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null,
                        List.of(new ModifierRequest("Doble shot", BigDecimal.ZERO)), null, null, null), 5, "waiter");

        // presencia explícita del campo ⇒ reemplazo completo: delete + inserts
        verify(itemModifierRepository).deleteByOrderItemId(300);
        ArgumentCaptor<ItemModifier> modifierCaptor = ArgumentCaptor.forClass(ItemModifier.class);
        verify(itemModifierRepository, times(1)).save(modifierCaptor.capture());
        assertEquals("Doble shot", modifierCaptor.getValue().getModifierName());
        assertEquals(300, modifierCaptor.getValue().getOrderItem().getId());
        assertEquals("Doble shot", response.modifiers().get(0).modifierName());
    }

    @Test
    @DisplayName("C-1c: modifiers=[] explícito vacía los modificadores (delete sin inserts)")
    void testUpdateItemModifiersEmptiedExplicitly() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findById(300)).thenReturn(Optional.of(item));
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemModifierRepository.findByOrderItemId(300)).thenReturn(List.of());

        OrderItemResponse response = orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, List.of(), null, null, null), 5, "waiter");

        // la lista vacía explícita ES presencia: reemplaza por vacío
        verify(itemModifierRepository).deleteByOrderItemId(300);
        verify(itemModifierRepository, never()).save(any(ItemModifier.class));
        assertTrue(response.modifiers().isEmpty());
    }

    @Test
    @DisplayName("C-1d: kitchen con {\"status\":\"PREPARING\",\"modifiers\":[]} responde 403 (§7.4 fila 3)")
    void testKitchenWithEmptyModifiersListForbidden() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByIdForUpdate(300)).thenReturn(Optional.of(item));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateItem(100, 300,
                new OrderItemUpdateRequest(null, null, List.of(), ItemStatus.PREPARING, null, null), 8, "kitchen"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("El rol de cocina solo puede actualizar el estado de preparación", ex.getMessage());
        // el endurecimiento C-1b: cualquier presencia de modifiers (aunque venga vacía)
        // es un campo ajeno al estado de despacho; la transición no se ejecuta.
        verify(orderItemRepository, never()).save(any(OrderItem.class));
        verifyNoInteractions(supplyRepository, supplyReservationRepository, recipeRepository);
    }
}
