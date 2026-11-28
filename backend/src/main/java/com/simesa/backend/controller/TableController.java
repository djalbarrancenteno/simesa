package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.TableRequest;
import com.simesa.backend.dto.TableResponse;
import com.simesa.backend.dto.TableStatusRequest;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.security.SecurityUtils;
import com.simesa.backend.service.TableService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador de mesas del salón (CH-M03-01, CH-M03-02, RF-11, RF-12).
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.3}.
 */
@RestController
@RequestMapping("/api/tables")
public class TableController {

    private final TableService tableService;

    public TableController(TableService tableService) {
        this.tableService = tableService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<TableResponse> listTables(@RequestParam(required = false) Integer sectorId,
                                         @RequestParam(required = false) TableStatus status,
                                         @RequestParam(required = false) Boolean isActive) {
        return tableService.listTables(sectorId, status, isActive);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public TableResponse getTable(@PathVariable Integer id) {
        return tableService.getTable(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<TableResponse> createTable(@Valid @RequestBody TableRequest request) {
        TableResponse response = tableService.createTable(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public TableResponse updateTable(@PathVariable Integer id, @Valid @RequestBody TableRequest request) {
        return tableService.updateTable(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<MessageResponse> deleteTable(@PathVariable Integer id) {
        return ResponseEntity.ok(tableService.deleteTable(id));
    }

    /**
     * Cambia el estado operativo de una mesa (CH-M03-02).
     * <p>
     * Hardening RBAC 27-11-2026 (RF-12): el rol se resuelve aquí y se entrega al
     * servicio; {@code @PreAuthorize} se mantiene en admin+waiter+cashier como
     * defensa en profundidad. El control fino (cajero = solo liberación) vive en
     * {@code TableService.patchStatus}.
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_cashier')")
    public ResponseEntity<TableResponse> patchStatus(@PathVariable Integer id,
                                                     @Valid @RequestBody TableStatusRequest request) {
        return ResponseEntity.ok(tableService.patchStatus(id, request, SecurityUtils.getCurrentUserRole()));
    }
}
