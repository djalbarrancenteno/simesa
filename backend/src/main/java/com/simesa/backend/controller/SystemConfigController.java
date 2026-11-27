package com.simesa.backend.controller;

import com.simesa.backend.dto.SystemConfigRequest;
import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.service.SystemConfigService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Controlador de la configuración del sistema (RF-30, RF-31;
 * {@code MODULO5_BACKEND_SPEC.md §4.7} y {@code MODULO6_BACKEND_SPEC.md §4.3}).
 * <p>
 * {@code GET} para todo rol autenticado (tasa y alícuotas para mostrar montos);
 * {@code PUT} exclusivo del Administrador sobre la fila única {@code id = 1};
 * {@code POST /logo} exclusivo del Administrador (multipart) y {@code GET /logo}
 * para los cuatro roles autenticados (M6, RF-30).
 * <p>
 * (H-03, Fase 7.1 §5.2) La descarga del logotipo añade
 * {@code X-Content-Type-Options: nosniff} y el formato se valida por magic bytes
 * (PNG/JPG/WEBP) en la carga.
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

    /**
     * Carga del logotipo (RF-30, §4.3.1; H-03 Fase 7.1 §5.2): multipart/form-data con
     * part {@code file}, PNG/JPG/WEBP ≤ 2 MB validados por magic bytes; fija el
     * {@code logoPath} canónico y devuelve la configuración.
     */
    @PostMapping("/logo")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public SystemConfigResponse uploadLogo(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        return systemConfigService.uploadLogo(file);
    }

    /**
     * Descarga del logotipo (RF-30, §4.3.2): bytes crudos con Content-Type de imagen
     * derivado de los magic bytes del contenido (H-03), sin envoltura JSON, con
     * {@code X-Content-Type-Options: nosniff}; 404 si no está configurado.
     */
    @GetMapping("/logo")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public ResponseEntity<byte[]> getLogo() {
        SystemConfigService.LogoFile logo = systemConfigService.getLogo();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logo.contentType()))
                // (H-03, Fase 7.1 §5.2) Impide que el navegador adivine el tipo del contenido.
                .header("X-Content-Type-Options", "nosniff")
                .body(logo.content());
    }
}