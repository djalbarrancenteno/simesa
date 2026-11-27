package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Resumen de cobros de un turno de caja (RF-34, {@code MODULO5_BACKEND_SPEC.md §4.2.6}).
 * <p>
 * Todos los agregados se calculan sobre las facturas <b>no anuladas</b> del turno
 * (reversi�n de ingresos por consulta, {@code §6.5}). {@code expectedCashLcu} /
 * {@code expectedCashFc} aplican la f�rmula congelada de arqueo ({@code §6.4}):
 * apertura + cobros en efectivo − vueltos + IGTF cobrado en Bs (solo en LCU).
 */
public record CashShiftSummaryResponse(
        Long invoicesCount,
        Long voidedInvoicesCount,
        BigDecimal totalInvoicedLcu,
        BigDecimal cashPaidLcu,
        BigDecimal cashPaidFc,
        BigDecimal changeGivenLcu,
        BigDecimal changeGivenFc,
        BigDecimal igtfCollectedLcu,
        BigDecimal electronicTotalLcu,
        BigDecimal expectedCashLcu,
        BigDecimal expectedCashFc) {
}
