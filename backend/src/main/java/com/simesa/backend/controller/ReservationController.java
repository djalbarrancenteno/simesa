package com.simesa.backend.controller;

import com.simesa.backend.dto.ConvertReservationRequest;
import com.simesa.backend.dto.OrderResponse;
import com.simesa.backend.dto.ReservationRequest;
import com.simesa.backend.dto.ReservationResponse;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Controlador de reservas formales (Módulo 7, Fase 7.1).
 * Trazabilidad: {@code MODULO7_BACKEND_SPEC.md §4} (RBAC §3 RN-R8).
 * <p>
 * Roles (hardening RBAC 27-11-2026, RF-12/RN-R8 según
 * {@code MODULO7_BACKEND_SPEC.md §3}, nota de ratificación):
 * consultas (GET) para los cuatro roles — el cajero es solo lectura;
 * escritura (POST/PUT/DELETE) exclusiva de admin y waiter; conversión
 * reserva→comanda (RN-R6) también exclusiva de admin y waiter.
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final UserRepository userRepository;

    public ReservationController(ReservationService reservationService, UserRepository userRepository) {
        this.reservationService = reservationService;
        this.userRepository = userRepository;
    }

    /** Lista con filtros combinables (status, tableId, rango de fechas inclusivo en UTC). */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<ReservationResponse> listReservations(
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) Integer tableId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return reservationService.listReservations(status, tableId, from, to);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public ReservationResponse getReservation(@PathVariable Integer id) {
        return reservationService.getReservation(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<ReservationResponse> createReservation(
            @Valid @RequestBody ReservationRequest request) {
        ReservationResponse response = reservationService.createReservation(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ReservationResponse updateReservation(@PathVariable Integer id,
                                                 @Valid @RequestBody ReservationRequest request) {
        return reservationService.updateReservation(id, request);
    }

    /** Cancelación lógica (RN-R5): devuelve la reserva cancelada. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ReservationResponse cancelReservation(@PathVariable Integer id) {
        return reservationService.cancelReservation(id);
    }

    /** Conversión reserva→comanda (RN-R6): 201 con la comanda creada (M3). */
    @PostMapping("/{id}/convert")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter')")
    public ResponseEntity<OrderResponse> convertReservation(
            @PathVariable Integer id,
            @Valid @RequestBody ConvertReservationRequest request) {
        OrderResponse response = reservationService.convertReservation(id, request,
                SecurityUtils.getCurrentUserId(userRepository), SecurityUtils.getCurrentUserRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
