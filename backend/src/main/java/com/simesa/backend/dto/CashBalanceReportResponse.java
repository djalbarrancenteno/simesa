package com.simesa.backend.dto;

import java.util.List;

/**
 * Respuesta del balance de caja consolidado (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.1}):
 * filas por turno ordenadas cronológicamente (openedAt ASC, id ASC) y totales
 * consolidados = Σ filas. Los filtros se devuelten tal como fueron solicitados.
 */
public record CashBalanceReportResponse(
        String from,
        String to,
        Integer userId,
        Integer cashShiftId,
        int shiftsCount,
        CashBalanceTotalsResponse totals,
        List<CashBalanceShiftRowResponse> shifts) {
}