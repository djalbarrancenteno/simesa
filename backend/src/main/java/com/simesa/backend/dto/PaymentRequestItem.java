package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Elemento de pago del cobro mixto (RF-23, {@code MODULO5_BACKEND_SPEC.md §4.4.1}).
 * <p>
 * Coherencia por m�todo (regla 5 de §4.4.3, validada en el servicio con literales §4.8):
 * {@code CASH_LCU} exige {@code amountPaidLcu > 0} y sin {@code amountPaidFc};
 * {@code CASH_FC} exige {@code amountPaidFc > 0} y sin {@code amountPaidLcu};
 * electr�nicos ({@code DEBIT_CARD}/{@code CREDIT_CARD}/{@code TRANSFER}/{@code MOBILE_PAYMENT})
 * se registran en LCU con {@code referenceNumber} no vac�o.
 * <p>
 * Nunca acepta {@code sequentialNumber}, {@code emissionDate} ni {@code exchangeRate}
 * (RN-03; sello de tasa §11.15): el servidor asigna/sella esos valores.
 */
public record PaymentRequestItem(
        @NotNull(message = "El método de pago es obligatorio")
        com.simesa.backend.model.enums.PaymentMethod paymentMethod,
        @DecimalMin(value = "0.0", message = "Los montos del pago no pueden ser negativos")
        BigDecimal amountPaidLcu,
        @DecimalMin(value = "0.0", message = "Los montos del pago no pueden ser negativos")
        BigDecimal amountPaidFc,
        @Size(max = 100, message = "El número de referencia no puede exceder 100 caracteres")
        String referenceNumber) {
}
