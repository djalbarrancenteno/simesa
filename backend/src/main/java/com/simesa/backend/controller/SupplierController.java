package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplierRequest;
import com.simesa.backend.dto.SupplierResponse;
import com.simesa.backend.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/suppliers")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<SupplierResponse> listSuppliers(@RequestParam(required = false) Boolean isActive) {
        return supplierService.listSuppliers(isActive);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public SupplierResponse getSupplier(@PathVariable Integer id) {
        return supplierService.getSupplier(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SupplierResponse createSupplier(@Valid @RequestBody SupplierRequest request) {
        return supplierService.createSupplier(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SupplierResponse updateSupplier(@PathVariable Integer id,
                                           @Valid @RequestBody SupplierRequest request) {
        return supplierService.updateSupplier(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deactivateSupplier(@PathVariable Integer id) {
        return supplierService.deactivateSupplier(id);
    }
}
