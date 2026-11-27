package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Totales de ventas del reporte operativo (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.2}):
 * facturas NO anuladas del alcance; los montos se leen sellados de {@code invoices}
 * (RN-02/RN-03/RN-07), nunca recalculados.
 */
public record SalesTotalsResponse(
        long invoicesCount,
        BigDecimal subtotalLcu,
        BigDecimal taxLcu,
        BigDecimal igtfLcu,
        BigDecimal totalLcu) {
}