package com.simesa.backend.controller;

import com.simesa.backend.dto.SystemConfigRequest;
import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.service.SystemConfigService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador de la configuración del sistema (RF-30, RF-31;
 * {@code MODULO5_BACKEND_SPEC.md §4.7}).
 * <p>
 * {@code GET} para todo rol autenticado (tasa y al�cuotas para mostrar montos);
 * {@code PUT} exclusivo del Administrador sobre la fila �nica {@code id = 1}.
 */
@RestController
@RequestMapping("/api/system-config")
public class SystemConfigController {

    private final SystemConfigService systemConfigService;

    public SystemConfigController(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public SystemConfigResponse getSystemConfig() {
        return systemConfigService.getSystemConfig();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SystemConfigResponse updateSystemConfig(@Valid @RequestBody SystemConfigRequest request) {
        return systemConfigService.updateSystemConfig(request);
    }
}
