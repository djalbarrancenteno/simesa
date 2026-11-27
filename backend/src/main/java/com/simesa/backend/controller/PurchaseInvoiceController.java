package com.simesa.backend.controller;

import com.simesa.backend.dto.PurchaseInvoiceRequest;
import com.simesa.backend.dto.PurchaseInvoiceResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.PurchaseInvoiceService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/purchase-invoices")
public class PurchaseInvoiceController {

    private final PurchaseInvoiceService purchaseInvoiceService;
    private final UserRepository userRepository;

    public PurchaseInvoiceController(PurchaseInvoiceService purchaseInvoiceService,
                                     UserRepository userRepository) {
        this.purchaseInvoiceService = purchaseInvoiceService;
        this.userRepository = userRepository;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public PurchaseInvoiceResponse createPurchaseInvoice(@Valid @RequestBody PurchaseInvoiceRequest request) {
        return purchaseInvoiceService.createPurchaseInvoice(request, obtenerUsuarioAutenticadoId());
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<PurchaseInvoiceResponse> listPurchaseInvoices(@RequestParam(required = false) Integer supplierId,
                                                              @RequestParam(required = false) Integer userId,
                                                              @RequestParam(required = false) LocalDate fromDate,
                                                              @RequestParam(required = false) LocalDate toDate) {
        return purchaseInvoiceService.listPurchaseInvoices(supplierId, userId, fromDate, toDate);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public PurchaseInvoiceResponse getPurchaseInvoice(@PathVariable Integer id) {
        return purchaseInvoiceService.getPurchaseInvoice(id);
    }

    /** Resuelve el id del usuario autenticado desde el contexto de seguridad (auditoría). */
    private Integer obtenerUsuarioAutenticadoId() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .map(User::getId)
                .orElseThrow(() -> ApiException.notFound("Usuario autenticado no encontrado"));
    }
}
