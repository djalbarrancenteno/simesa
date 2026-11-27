package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Totales consolidados del balance de caja (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.1}):
 * suma de las filas por turno. Los montos provienen de los valores sellados de las
 * facturas (RN-02/RN-03/RN-07); {@code finalCountedCashLcu} y {@code differenceLcu} solo
 * consolidan turnos CLOSED (un turno OPEN no tiene acta) y son {@code null} si no hay
 * turnos cerrados en el alcance.
 */
public record CashBalanceTotalsResponse(
        long invoicesCount,
        long voidedInvoicesCount,
        BigDecimal subtotalLcu,
        BigDecimal taxLcu,
        BigDecimal igtfLcu,
        BigDecimal salesLcu,
        BigDecimal cashPaidLcu,
        BigDecimal cashPaidFc,
        BigDecimal changeGivenLcu,
        BigDecimal changeGivenFc,
        BigDecimal electronicLcu,
        BigDecimal expectedCashLcu,
        BigDecimal expectedCashFc,
        BigDecimal finalCountedCashLcu,
        BigDecimal differenceLcu) {
}