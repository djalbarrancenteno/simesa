package com.simesa.backend.controller;

import com.simesa.backend.dto.CreateTerminalRequest;
import com.simesa.backend.dto.AuthorizationRequest;
import com.simesa.backend.dto.TerminalResponse;
import com.simesa.backend.dto.UpdateTerminalRequest;
import com.simesa.backend.service.TerminalService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controlador de terminales (CH-M01-06, RF-04): registro, autorización, baja
 * (exclusivos de admin) y latido real de dispositivo (autenticado).
 * <p>
 * (Limpieza 27-11-2026) Se eliminaron los métodos muertos
 * {@code createTerminalForWaiter/Kitchen/Cashier}: handlers sin
 * {@code @PostMapping} (inalcanzables por HTTP) que además contradecían RF-04
 * (el registro de terminales es exclusivo del Administrador).
 */
@RestController
@RequestMapping("/api/terminals")
public class TerminalsController {

    private final TerminalService terminalService;

    public TerminalsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    /**
     * LISTAR TERMINALES - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * (27-11-2026) Alineado con el filtro de seguridad: {@code /api/terminals/**}
     * es admin-only en {@code SecurityConfig} (contrato §11.2), por lo que la
     * defensa en profundidad exige la misma guardia aquí.
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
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
     * LATIDO DE TERMINAL (RF-04): cualquier dispositivo autenticado (JWT de su
     * operador) anuncia su presencia real. Única vía que marca un terminal como
     * CONECTADO; requiere que el Administrador lo haya autorizado antes
     * (403 "El terminal no está autorizado"; 404 si el código no existe).
     * @PreAuthorize("isAuthenticated()")
     */
    @PostMapping("/{code}/heartbeat")
    @PreAuthorize("isAuthenticated()")
    public TerminalResponse heartbeat(@PathVariable String code) {
        return terminalService.heartbeat(code);
    }
}