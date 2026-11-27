package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Totales de anulaciones del reporte operativo (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.2}):
 * facturas anuladas del alcance con su total y el conteo de notas por acción de
 * inventario ({@code REINTEGRATE} reintegrado / {@code WASTE} merma).
 */
public record VoidsTotalsResponse(
        long voidedInvoicesCount,
        BigDecimal voidedTotalLcu,
        long reintegratedCount,
        long wasteCount) {
}