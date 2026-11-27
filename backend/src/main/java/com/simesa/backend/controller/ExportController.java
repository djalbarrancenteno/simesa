package com.simesa.backend.controller;

import com.simesa.backend.service.ExportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controlador de exportación para auditoría externa del Módulo 6 (RF-33, CH-M06-04;
 * {@code MODULO6_BACKEND_SPEC.md §4.4}).
 * <p>
 * Exclusivo del Administrador. Devuelve el archivo como adjunto con
 * {@code Content-Disposition: attachment; filename="<dataset-es>_<UTCyyyyMMdd_HHmmss>.<ext>"}.
 */
@RestController
@RequestMapping("/api/exports")
public class ExportController {

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    /**
     * Exporta el dataset indicado ({@code sales} | {@code purchases} | {@code voids}) en
     * {@code csv} (default) o {@code xlsx}, con filtros de fecha, cajero y turno.
     */
    @GetMapping("/{dataset}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ResponseEntity<byte[]> export(
            @PathVariable String dataset,
            @RequestParam(required = false, defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) Integer cashShiftId) {
        ExportService.ExportFile file = exportService.export(dataset, format, from, to, userId, cashShiftId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
                .body(file.content());
    }
}