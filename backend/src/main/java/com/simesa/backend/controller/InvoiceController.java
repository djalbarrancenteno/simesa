package com.simesa.backend.controller;

import com.simesa.backend.dto.CollectPaymentRequest;
import com.simesa.backend.dto.InvoiceResponse;
import com.simesa.backend.dto.VoidInvoiceRequest;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.InvoiceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador de cobros y facturas (RF-23, RF-24, RF-35, RNF-06, RN-07, RN-08;
 * {@code MODULO5_BACKEND_SPEC.md §§4.4-4.6}).
 * <p>
 * No existen {@code PUT} ni {@code DELETE} de facturas (RNF-06/RN-07): la �nica
 * correcci�n es {@code POST /{id}/void}, exclusiva del Administrador. El correlativo
 * {@code FAC-NNNNNN} y la tasa sellada son asignados por el servidor; el cliente
 * nunca los env�a.
 */
@RestController
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final UserRepository userRepository;

    public InvoiceController(InvoiceService invoiceService, UserRepository userRepository) {
        this.invoiceService = invoiceService;
        this.userRepository = userRepository;
    }

    /** Cobro mixto transaccional (RF-23, RN-08); 201 con la factura completa emitida. */
    @PostMapping("/api/orders/{id}/payments")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public ResponseEntity<InvoiceResponse> collectPayment(@PathVariable Integer id,
                                                          @Valid @RequestBody CollectPaymentRequest request) {
        InvoiceResponse response = invoiceService.collectPayment(
                id,
                request,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** Listado de facturas con filtros combinables; filtro impl�cito por turno del cajero (§4.5.1). */
    @GetMapping("/api/invoices")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public List<InvoiceResponse> listInvoices(
            @RequestParam(required = false) Integer cashShiftId,
            @RequestParam(required = false) Integer orderId) {
        return invoiceService.getInvoices(
                cashShiftId,
                orderId,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
    }

    /** Detalle de factura con detalles, pagos, tasa sellada y estado de anulaci�n (§4.5.2). */
    @GetMapping("/api/invoices/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_cashier','ROLE_admin')")
    public InvoiceResponse getInvoice(@PathVariable Integer id) {
        return invoiceService.getInvoice(
                id,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
    }

    /** Anulación con motivo y acción de inventario; exclusiva del Administrador (RF-35). */
    @PostMapping("/api/invoices/{id}/void")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public InvoiceResponse voidInvoice(@PathVariable Integer id,
                                       @Valid @RequestBody VoidInvoiceRequest request) {
        return invoiceService.voidInvoice(
                id,
                request,
                SecurityUtils.getCurrentUserId(userRepository),
                SecurityUtils.getCurrentUserRole());
    }
}
