package com.simesa.backend.service;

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
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Sector;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100)).thenReturn(List.of(item));
        when(customerOrderRepository.save(any(CustomerOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "waiter");

        assertEquals(OrderStatus.SENT, response.status());
        assertEquals(1, response.items().size());
    }

    @Test
    @DisplayName("CH-M03-07: Transicion no contemplada en la matriz responde 409")
    void testApplyStatusTransitionNotAllowed() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.PAID, null), 5, "admin"));
        assertTrue(ex.getMessage().contains("no permitida"));
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
    }

    @Test
    @DisplayName("CH-M03-07: Rol sin permiso sobre la transicion responde 403")
    void testApplyStatusTransitionRoleForbidden() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.SENT, null), 5, "cashier"));
        assertTrue(ex.getMessage().contains("permiso"));
    }

    @Test
    @DisplayName("CH-M03-07: Anular comanda exige motivo")
    void testApplyStatusTransitionCancelWithoutReason() {
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () -> orderService.applyStatusTransition(100,
                new OrderStatusUpdateRequest(OrderStatus.CANCELLED, null), 5, "waiter"));
        assertTrue(ex.getMessage().contains("motivo"));
    }

    @Test
    @DisplayName("CH-M03-07: Precuenta con items pendientes responde 409")
    void testApplyStatusTransitionPrebillWithPendingItems() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(100)).thenReturn(Optional.of(order));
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
}
