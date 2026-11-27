package com.simesa.backend.controller;

import com.simesa.backend.dto.PreparationAreaRequest;
import com.simesa.backend.dto.PreparationAreaResponse;
import com.simesa.backend.service.PreparationAreaService;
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
 * Controlador de áreas de preparación (RF-18, CH-M04-01).
 * <p>
 * Trazabilidad: {@code MODULO4_BACKEND_SPEC.md §4.2}. No existe {@code GET /{id}}: la lista
 * completa es pequeña y sirve de caché del cliente (§4.2). El borrado es físico y responde
 * {@code 204} sin cuerpo (desviación del patrón M3, decisión §11.13).
 */
@RestController
@RequestMapping("/api/preparation-areas")
public class PreparationAreaController {

    private final PreparationAreaService preparationAreaService;

    public PreparationAreaController(PreparationAreaService preparationAreaService) {
        this.preparationAreaService = preparationAreaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<PreparationAreaResponse> listAreas() {
        return preparationAreaService.listAreas();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<PreparationAreaResponse> createArea(@Valid @RequestBody PreparationAreaRequest request) {
        PreparationAreaResponse response = preparationAreaService.createArea(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public PreparationAreaResponse updateArea(@PathVariable Integer id,
                                               @Valid @RequestBody PreparationAreaRequest request) {
        return preparationAreaService.updateArea(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<Void> deleteArea(@PathVariable Integer id) {
        preparationAreaService.deleteArea(id);
        return ResponseEntity.noContent().build();
    }
}
