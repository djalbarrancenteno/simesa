package com.simesa.backend.controller;

import com.simesa.backend.dto.CashShiftCloseRequest;
import com.simesa.backend.dto.CashShiftCloseResponse;
import com.simesa.backend.dto.CashShiftOpenRequest;
import com.simesa.backend.dto.CashShiftResponse;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.CashShiftService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador de turnos de caja (RF-34, RN-08; {@code MODULO5_BACKEND_SPEC.md §4.2}).
 * <p>
 * El {@code userId} y el rol SIEMPRE se resuelven del {@code SecurityContext}
 * (SecurityUtils); ning�n endpoint acepta el usuario en el body. {@code 201} en
 * apertura, {@code 200} en consultas y cierre.
 */
@RestController
@RequestMapping("/api/cash-shifts")
public class CashShiftController {

    private final CashShiftService cashShiftService;
    private final UserRepository userRepository;

    public CashShiftController(CashShiftService cashShiftService, UserRepository userRepository) {
        this.cashShiftService = cashShiftService;
        this.userRepository = userRepository;
    }

    /** Apertura de turno (RN-08; 409 si ya tiene uno abierto). */
    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public ResponseEntity<CashShiftResponse> openCashShift(
            @Valid @RequestBody(required = false) CashShiftOpenRequest request) {
        CashShiftOpenRequest effective = request != null ? request : new CashShiftOpenRequest(null, null);
        CashShiftResponse response = cashShiftService.openCashShift(
                effective, SecurityUtils.getCurrentUserId(userRepository));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** Listado con filtros combinables; filtro impl�cito por rol (§4.2.2). */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public List<CashShiftResponse> listCashShifts(
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) CashShiftStatus status) {
        return cashShiftService.getCashShifts(
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole(),
                userId,
                status);
    }

    /** Turno abierto del usuario autenticado (404 si no lo tiene). */
    @GetMapping("/active")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public CashShiftResponse getActiveCashShift() {
        return cashShiftService.getActiveCashShift(SecurityUtils.getCurrentUserId(userRepository));
    }

    /** Detalle con resumen de cobros ({@code summary}); 403 al cajero ajeno. */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public CashShiftResponse getCashShift(@PathVariable Integer id) {
        return cashShiftService.getCashShift(
                id,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
    }

    /** Cierre con arqueo (acta inmutable; 409 si ya cerrado; §6.4). */
    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public CashShiftCloseResponse closeCashShift(@PathVariable Integer id,
                                                 @Valid @RequestBody CashShiftCloseRequest request) {
        return cashShiftService.closeCashShift(
                id,
                request,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
    }
}
