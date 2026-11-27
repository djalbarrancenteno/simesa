package com.simesa.backend.controller;

import com.simesa.backend.dto.OrderItemRequest;
import com.simesa.backend.dto.OrderItemResponse;
import com.simesa.backend.dto.OrderItemUpdateRequest;
import com.simesa.backend.dto.OrderMergeRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderStatusUpdateRequest;
import com.simesa.backend.dto.OrderTransferRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para OrderController, sin MockMvc. La sesion JWT se simula
 * mediante SecurityContextHolder (SecurityUtils resuelve el usuario autenticado).
 */
@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock
    private OrderService orderService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderController orderController;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(5);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("mesonero1", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_waiter"))));
        when(userRepository.findByUsername("mesonero1")).thenReturn(Optional.of(user));
    }

    private static OrderResponse sampleOrderResponse() {
        return new OrderResponse(100, UUID.randomUUID(), 10, "M-01", 5, "Juan Perez", 2,
                "Cliente", null, OrderStatus.OPEN, "Abierta", List.of(), BigDecimal.ZERO, 0,
                "SYNCED", null, null);
    }

    private static OrderItemResponse sampleItemResponse() {
        return new OrderItemResponse(300, UUID.randomUUID(), 100, 20, "Cerveza", 2,
                new BigDecimal("10.00"), new BigDecimal("20.00"), ItemStatus.PENDING, "Pendiente",
                "Cocina", null, List.of(), null, null, null, null, false, BigDecimal.ZERO, null, null);
    }

    @Test
    @DisplayName("CH-M03-03: Crear comanda responde 201")
    void testCreateOrderCreated() {
        authenticate();
        OrderRequest request = new OrderRequest(null, 10, null, 2, "Cliente", null);
        when(orderService.openOrder(request, 5, "waiter"))
                .thenReturn(new OrderService.OpenOrderResult(sampleOrderResponse(), true));

        ResponseEntity<OrderResponse> entity = orderController.createOrder(request);

        assertEquals(201, entity.getStatusCode().value());
        assertNotNull(entity.getBody());
        verify(orderService).openOrder(request, 5, "waiter");
    }

    @Test
    @DisplayName("CH-M03-08: Replay de apertura responde 200")
    void testCreateOrderReplayReturns200() {
        authenticate();
        OrderRequest request = new OrderRequest(null, 10, null, 2, "Cliente", null);
        when(orderService.openOrder(request, 5, "waiter"))
                .thenReturn(new OrderService.OpenOrderResult(sampleOrderResponse(), false));

        ResponseEntity<OrderResponse> entity = orderController.createOrder(request);

        assertEquals(200, entity.getStatusCode().value());
    }

    @Test
    @DisplayName("CH-M03-03: Sin sesion la apertura responde 401")
    void testCreateOrderWithoutSession() {
        OrderRequest request = new OrderRequest(null, 10, null, 2, "Cliente", null);

        ApiException ex = assertThrows(ApiException.class, () -> orderController.createOrder(request));
        assertTrue(ex.getMessage().contains("Sesión inválida"));
        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("CH-M03-03: Listar comandas con filtros")
    void testListOrders() {
        when(orderService.getOrders(OrderStatus.OPEN, 10, 5)).thenReturn(List.of(sampleOrderResponse()));

        List<OrderResponse> result = orderController.listOrders(OrderStatus.OPEN, 10, 5);

        assertEquals(1, result.size());
        verify(orderService).getOrders(OrderStatus.OPEN, 10, 5);
    }

    @Test
    @DisplayName("CH-M03-03: Obtener comanda por id")
    void testGetOrder() {
        when(orderService.getOrder(100)).thenReturn(sampleOrderResponse());

        OrderResponse result = orderController.getOrder(100);

        assertEquals(100, result.id());
        verify(orderService).getOrder(100);
    }

    @Test
    @DisplayName("CH-M03-03: Obtener comanda activa por mesa")
    void testGetActiveOrder() {
        when(orderService.getActiveOrder(10)).thenReturn(sampleOrderResponse());

        OrderResponse result = orderController.getActiveOrder(10);

        assertEquals(10, result.tableId());
        verify(orderService).getActiveOrder(10);
    }

    @Test
    @DisplayName("CH-M03-07: Cambio de estado delega con usuario autenticado")
    void testPatchStatus() {
        authenticate();
        OrderStatusUpdateRequest request = new OrderStatusUpdateRequest(OrderStatus.SENT, null);
        when(orderService.applyStatusTransition(100, request, 5, "waiter")).thenReturn(sampleOrderResponse());

        ResponseEntity<OrderResponse> entity = orderController.patchStatus(100, request);

        assertEquals(200, entity.getStatusCode().value());
        verify(orderService).applyStatusTransition(100, request, 5, "waiter");
    }

    @Test
    @DisplayName("CH-M03-06: Agregar item responde 201")
    void testAddItem() {
        authenticate();
        OrderItemRequest request = new OrderItemRequest(null, 20, 2, null, null, null, null);
        when(orderService.addItem(100, request, 5, "waiter")).thenReturn(sampleItemResponse());

        ResponseEntity<OrderItemResponse> entity = orderController.addItem(100, request);

        assertEquals(201, entity.getStatusCode().value());
        assertEquals(300, entity.getBody().id());
    }

    @Test
    @DisplayName("CH-M03-07: Anular item delega motivo y autorizacion")
    void testCancelItem() {
        authenticate();
        when(orderService.cancelItem(100, 300, "Motivo", 9, 5, "waiter")).thenReturn(sampleItemResponse());

        ResponseEntity<OrderItemResponse> entity = orderController.cancelItem(100, 300, "Motivo", 9);

        assertEquals(200, entity.getStatusCode().value());
        verify(orderService).cancelItem(100, 300, "Motivo", 9, 5, "waiter");
    }

    @Test
    @DisplayName("CH-M03-05: Traslado delega en el servicio")
    void testTransferOrder() {
        authenticate();
        OrderTransferRequest request = new OrderTransferRequest(11, null);
        when(orderService.transferOrder(100, request, 5, "waiter")).thenReturn(sampleOrderResponse());

        ResponseEntity<OrderResponse> entity = orderController.transferOrder(100, request);

        assertEquals(200, entity.getStatusCode().value());
        verify(orderService).transferOrder(100, request, 5, "waiter");
    }

    @Test
    @DisplayName("CH-M03-05: Fusion delega en el servicio")
    void testMergeOrders() {
        authenticate();
        OrderMergeRequest request = new OrderMergeRequest(90);
        when(orderService.mergeOrders(100, request, 5, "waiter")).thenReturn(sampleOrderResponse());

        ResponseEntity<OrderResponse> entity = orderController.mergeOrders(100, request);

        assertEquals(200, entity.getStatusCode().value());
        verify(orderService).mergeOrders(100, request, 5, "waiter");
    }

    @Test
    @DisplayName("M4 §9.2 (regresión): PATCH items delega orderId, itemId, request, userId y rol como en M3")
    void testUpdateItemDelegates() {
        authenticate();
        OrderItemUpdateRequest request = new OrderItemUpdateRequest(null, "Sin cebolla", null, null, null, null);
        when(orderService.updateItem(100, 300, request, 5, "waiter")).thenReturn(sampleItemResponse());

        ResponseEntity<OrderItemResponse> entity = orderController.updateItem(100, 300, request);

        assertEquals(200, entity.getStatusCode().value());
        assertEquals(300, entity.getBody().id());
        verify(orderService).updateItem(100, 300, request, 5, "waiter");
    }

    @Test
    @DisplayName("M4 §4.4.3: el rol kitchen autenticado llega al servicio (matriz §7.4 verificable)")
    void testUpdateItemKitchenRoleReachesService() {
        // Sesión JWT simulada de cocina: la anotación admite ROLE_kitchen y es el servicio
        // el que impone la matriz de §4.4.3 (restricción de servicio, §5 regla 1).
        User kitchenUser = new User();
        kitchenUser.setId(8);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cocina1", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_kitchen"))));
        when(userRepository.findByUsername("cocina1")).thenReturn(Optional.of(kitchenUser));
        OrderItemUpdateRequest request = new OrderItemUpdateRequest(null, null, null, ItemStatus.PREPARING, null, null);
        when(orderService.updateItem(100, 300, request, 8, "kitchen")).thenReturn(sampleItemResponse());

        ResponseEntity<OrderItemResponse> entity = orderController.updateItem(100, 300, request);

        assertEquals(200, entity.getStatusCode().value());
        verify(orderService).updateItem(100, 300, request, 8, "kitchen");
    }
}
