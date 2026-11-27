package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Fila de un turno dentro del balance de caja consolidado (RF-32,
 * {@code MODULO6_BACKEND_SPEC.md §4.1}). El bloque {@code summary} es exactamente el
 * cálculo de M5 (§6.4/§6.5, componente compartido {@code CashShiftSummaryCalculator});
 * las marcas de tiempo viajan como texto ISO-8601 UTC.
 */
public record CashBalanceShiftRowResponse(
        Integer id,
        Integer userId,
        String cashierName,
        String openedAt,
        String closedAt,
        String status,
        String statusLabel,
        BigDecimal initialCashLcu,
        BigDecimal initialCashFc,
        CashShiftSummaryResponse summary) {
}