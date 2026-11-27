package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Desglose de pagos por método del reporte operativo (RF-32,
 * {@code MODULO6_BACKEND_SPEC.md §4.2}). Una fila por método con al menos una
 * transacción; {@code paymentMethodLabel} se deriva del enum y nunca se acepta de entrada.
 */
public record PaymentMethodBreakdownResponse(
        String paymentMethod,
        String paymentMethodLabel,
        long transactionsCount,
        BigDecimal amountPaidLcu,
        BigDecimal amountPaidFc,
        BigDecimal changeGivenLcu,
        BigDecimal changeGivenFc) {
}