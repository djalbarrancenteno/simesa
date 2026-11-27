package com.simesa.backend.controller;

import com.simesa.backend.dto.CashBalanceReportResponse;
import com.simesa.backend.dto.OperationsReportResponse;
import com.simesa.backend.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controlador de reportes del Módulo 6 (RF-32, CH-M06-03;
 * {@code MODULO6_BACKEND_SPEC.md §§4.1-4.2}).
 * <p>
 * Exclusivo del Administrador (función de supervisión/auditoría, §11.3): el cajero
 * conserva su visibilidad de caja por los endpoints de M5 ({@code /api/cash-shifts}).
 * Una fecha malformada responde 400 "Parámetro de la solicitud inválido" vía el
 * manejador global (convención M3 §3.2).
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** Balance de caja consolidado por turno + totales (§4.1). */
    @GetMapping("/cash-balance")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public CashBalanceReportResponse getCashBalanceReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) Integer cashShiftId) {
        return reportService.getCashBalanceReport(from, to, userId, cashShiftId);
    }

    /** Reporte operativo: ventas, anulaciones, pagos por método y compras (§4.2). */
    @GetMapping("/operations")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public OperationsReportResponse getOperationsReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) Integer cashShiftId) {
        return reportService.getOperationsReport(from, to, userId, cashShiftId);
    }
}