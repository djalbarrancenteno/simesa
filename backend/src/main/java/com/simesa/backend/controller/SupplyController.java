package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplyRequest;
import com.simesa.backend.dto.SupplyResponse;
import com.simesa.backend.service.SupplyService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/supplies")
public class SupplyController {

    private final SupplyService supplyService;

    public SupplyController(SupplyService supplyService) {
        this.supplyService = supplyService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<SupplyResponse> listSupplies(@RequestParam(required = false) Boolean lowStock,
                                             @RequestParam(required = false) Boolean isActive) {
        return supplyService.listSupplies(lowStock, isActive);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public SupplyResponse getSupply(@PathVariable Integer id) {
        return supplyService.getSupply(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SupplyResponse createSupply(@Valid @RequestBody SupplyRequest request) {
        return supplyService.createSupply(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SupplyResponse updateSupply(@PathVariable Integer id,
                                       @Valid @RequestBody SupplyRequest request) {
        return supplyService.updateSupply(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deactivateSupply(@PathVariable Integer id) {
        return supplyService.deactivateSupply(id);
    }
}
