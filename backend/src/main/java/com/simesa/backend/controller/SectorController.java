package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SectorRequest;
import com.simesa.backend.dto.SectorResponse;
import com.simesa.backend.service.SectorService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador de sectores del salón (CH-M03-01, RF-11).
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.2}.
 */
@RestController
@RequestMapping("/api/sectors")
public class SectorController {

    private final SectorService sectorService;

    public SectorController(SectorService sectorService) {
        this.sectorService = sectorService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<SectorResponse> listSectors() {
        return sectorService.listSectors();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public SectorResponse getSector(@PathVariable Integer id) {
        return sectorService.getSector(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<SectorResponse> createSector(@Valid @RequestBody SectorRequest request) {
        SectorResponse response = sectorService.createSector(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SectorResponse updateSector(@PathVariable Integer id, @Valid @RequestBody SectorRequest request) {
        return sectorService.updateSector(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<MessageResponse> deleteSector(@PathVariable Integer id) {
        return ResponseEntity.ok(sectorService.deleteSector(id));
    }
}
