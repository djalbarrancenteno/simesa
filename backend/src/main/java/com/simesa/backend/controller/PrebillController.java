package com.simesa.backend.controller;

import com.simesa.backend.dto.PrebillResponse;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.InvoiceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador de precuenta (RF-21; {@code MODULO5_BACKEND_SPEC.md §4.3}).
 * <p>
 * Endpoint idempotente sin cuerpo: 201 si la comanda estaba {@code OPEN}/{@code SENT}
 * (transición delegada a {@code OrderService.applyStatusTransition}, mesa
 * {@code TO_BILL}) y 200 si ya estaba {@code PREBILL} (recalculada, sin persistir).
 * Roles: {@code cashier}/{@code admin} (decisión consciente §11.6 respecto al literal
 * «Mesonero o Cajero» de RF-21).
 */
@RestController
public class PrebillController {

    private final InvoiceService invoiceService;
    private final UserRepository userRepository;

    public PrebillController(InvoiceService invoiceService, UserRepository userRepository) {
        this.invoiceService = invoiceService;
        this.userRepository = userRepository;
    }

    @PostMapping("/api/orders/{id}/prebill")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public ResponseEntity<PrebillResponse> generatePrebill(@PathVariable Integer id) {
        InvoiceService.PrebillResult result = invoiceService.generatePrebill(
                id,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.response());
    }
}
