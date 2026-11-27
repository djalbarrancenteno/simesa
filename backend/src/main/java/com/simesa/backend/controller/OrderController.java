package com.simesa.backend.controller;

import com.simesa.backend.dto.OrderItemRequest;
import com.simesa.backend.dto.OrderItemResponse;
import com.simesa.backend.dto.OrderItemUpdateRequest;
import com.simesa.backend.dto.OrderMergeRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.OrderStatusUpdateRequest;
import com.simesa.backend.dto.OrderTransferRequest;
import com.simesa.backend.dto.OrderRequest;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador de comandas (RF-12, RF-13, RF-15, RF-16, RF-17, RN-01, RN-04, RN-05, RN-06).
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §§4.4, §4.6, §7}.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final UserRepository userRepository;

    public OrderController(OrderService orderService, UserRepository userRepository) {
        this.orderService = orderService;
        this.userRepository = userRepository;
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest request) {
        OrderService.OpenOrderResult result = orderService.openOrder(request, SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.orderResponse());
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<OrderResponse> listOrders(@RequestParam(required = false) OrderStatus status,
                                          @RequestParam(required = false) Integer tableId,
                                          @RequestParam(required = false) Integer userId) {
        return orderService.getOrders(status, tableId, userId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public OrderResponse getOrder(@PathVariable Integer id) {
        return orderService.getOrder(id);
    }

    @GetMapping("/active")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public OrderResponse getActiveOrder(@RequestParam Integer tableId) {
        return orderService.getActiveOrder(tableId);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_cashier')")
    public ResponseEntity<OrderResponse> patchStatus(@PathVariable Integer id,
                                                      @Valid @RequestBody OrderStatusUpdateRequest request) {
        OrderResponse response = orderService.applyStatusTransition(id, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderItemResponse> addItem(@PathVariable Integer id,
                                                      @Valid @RequestBody OrderItemRequest request) {
        OrderItemResponse response = orderService.addItem(id, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen')")
    public ResponseEntity<OrderItemResponse> updateItem(@PathVariable Integer id,
                                                         @PathVariable Integer itemId,
                                                         @Valid @RequestBody OrderItemUpdateRequest request) {
        // (M4) La anotación admite los tres roles; es OrderService.updateItem el que impone la
        // matriz de §4.4.3 (kitchen solo status de despacho, waiter 409, admin sin mezcla) —
        // restricción de servicio, verificable con Mockito (§5 regla complementaria 1).
        OrderItemResponse response = orderService.updateItem(id, itemId, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderItemResponse> cancelItem(@PathVariable Integer id,
                                                         @PathVariable Integer itemId,
                                                         @RequestParam(required = false) String reason,
                                                         @RequestParam(required = false) Integer authorizedByUserId) {
        OrderItemResponse response = orderService.cancelItem(id, itemId, reason, authorizedByUserId,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/transfer")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderResponse> transferOrder(@PathVariable Integer id,
                                                        @Valid @RequestBody OrderTransferRequest request) {
        OrderResponse response = orderService.transferOrder(id, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/merge")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderResponse> mergeOrders(@PathVariable Integer id,
                                                      @Valid @RequestBody OrderMergeRequest request) {
        OrderResponse response = orderService.mergeOrders(id, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.ok(response);
    }
}
