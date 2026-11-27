package com.simesa.backend.controller;

import com.simesa.backend.dto.InventoryAdjustmentRequest;
import com.simesa.backend.dto.InventoryAdjustmentResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.InventoryAdjustmentService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/inventory-adjustments")
public class InventoryAdjustmentController {

    private final InventoryAdjustmentService adjustmentService;
    private final UserRepository userRepository;

    public InventoryAdjustmentController(InventoryAdjustmentService adjustmentService,
                                         UserRepository userRepository) {
        this.adjustmentService = adjustmentService;
        this.userRepository = userRepository;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public InventoryAdjustmentResponse createInventoryAdjustment(@Valid @RequestBody InventoryAdjustmentRequest request) {
        // El usuario responsable se toma del contexto de seguridad (auditoría), no del cuerpo.
        return adjustmentService.createInventoryAdjustment(request, obtenerUsuarioAutenticadoId());
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<InventoryAdjustmentResponse> listInventoryAdjustments(@RequestParam(required = false) Integer supplyId,
                                                                      @RequestParam(required = false) String adjustmentType,
                                                                      @RequestParam(required = false) Integer userId,
                                                                      @RequestParam(required = false) LocalDate fromDate,
                                                                      @RequestParam(required = false) LocalDate toDate) {
        return adjustmentService.listInventoryAdjustments(supplyId, adjustmentType, userId, fromDate, toDate);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public InventoryAdjustmentResponse getInventoryAdjustment(@PathVariable Integer id) {
        return adjustmentService.getInventoryAdjustment(id);
    }

    /** Resuelve el id del usuario autenticado desde el contexto de seguridad (auditoría). */
    private Integer obtenerUsuarioAutenticadoId() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .map(User::getId)
                .orElseThrow(() -> ApiException.notFound("Usuario autenticado no encontrado"));
    }
}
