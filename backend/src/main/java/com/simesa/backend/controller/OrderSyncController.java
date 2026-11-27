package com.simesa.backend.controller;

import com.simesa.backend.dto.OrderSyncRequest;
import com.simesa.backend.dto.OrderSyncResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.OrderSyncService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador de sincronización offline de comandas (CH-M03-08, RF-13, RNF-01, RNF-09).
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.7, §6}.
 */
@RestController
@RequestMapping("/api/orders/sync")
public class OrderSyncController {

    private final OrderSyncService orderSyncService;
    private final UserRepository userRepository;

    public OrderSyncController(OrderSyncService orderSyncService, UserRepository userRepository) {
        this.orderSyncService = orderSyncService;
        this.userRepository = userRepository;
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderSyncResponse> sync(@Valid @RequestBody OrderSyncRequest request) {
        return ResponseEntity.ok(orderSyncService.sync(request, SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole()));
    }
}
