package com.simesa.backend.controller;

import com.simesa.backend.dto.CreateTerminalRequest;
import com.simesa.backend.dto.AuthorizationRequest;
import com.simesa.backend.dto.TerminalResponse;
import com.simesa.backend.dto.UpdateTerminalRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Terminal;
import com.simesa.backend.service.TerminalService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/terminals")
public class TerminalsController {

    private final TerminalService terminalService;

    public TerminalsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    /**
     * LISTAR TERMINALES - Roles: admin, waiter, kitchen, cashier (CH-M01-04 RBAC).
     * @PreAuthorize("hasAuthority('ROLE_admin') or hasAuthority('ROLE_waiter') or hasAuthority('ROLE_kitchen') or hasAuthority('ROLE_cashier')")
     */
    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_admin') or hasAuthority('ROLE_waiter') or hasAuthority('ROLE_kitchen') or hasAuthority('ROLE_cashier')")
    public List<TerminalResponse> listTerminals() {
        return terminalService.listTerminals();
    }

    /**
     * REGISTRAR NUEVO TERMINAL - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * CH-M01-06: código único, área válida, autorizado = false por defecto.
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public TerminalResponse createTerminal(@Valid @RequestBody CreateTerminalRequest request) {
        return terminalService.createTerminal(request);
    }

    /**
     * ACTUALIZAR TERMINAL - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public TerminalResponse updateTerminal(@PathVariable Integer id,
                                           @Valid @RequestBody UpdateTerminalRequest request) {
        return terminalService.updateTerminal(id, request);
    }

    /**
     * AUTORIZAR/DA DE BAJA TERMINAL - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * CH-M01-06: controlar estado isAuthorized via AuthorizationRequest.
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PostMapping("/{id}/authorize")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public TerminalResponse authorizeTerminal(@PathVariable Integer id,
                                              @Valid @RequestBody AuthorizationRequest request) {
        return terminalService.authorizeTerminal(id, request);
    }

    /**
     * REGISTRAR TERMINAL PARA MESERO - Solo ROLE_WAITER (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_waiter')")
    public TerminalResponse createTerminalForWaiter(@Valid @RequestBody CreateTerminalRequest request) {
        return terminalService.createTerminal(request);
    }

    /**
     * REGISTRAR TERMINAL PARA COCINA - Solo ROLE_KITCHEN (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_kitchen')")
    public TerminalResponse createTerminalForKitchen(@Valid @RequestBody CreateTerminalRequest request) {
        return terminalService.createTerminal(request);
    }

    /**
     * REGISTRAR TERMINAL PARA CAJERO - Solo ROLE_CASHIER (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_cashier')")
    public TerminalResponse createTerminalForCashier(@Valid @RequestBody CreateTerminalRequest request) {
        return terminalService.createTerminal(request);
    }
}