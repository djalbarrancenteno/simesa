package com.simesa.backend.dto;

import com.simesa.backend.model.Payment;
import com.simesa.backend.model.enums.PaymentMethod;

import java.math.BigDecimal;

/**
 * Pago registrado de una factura ({@code MODULO5_BACKEND_SPEC.md §4.5.2}).
 * <p>
 * {@code paymentMethod} viaja como c�digo ingl�s y {@code paymentMethodLabel} como
 * etiqueta espa�ol calculada en {@code from(...)}. {@code changeGivenLcu} /
 * {@code changeGivenFc} valen {@code 0.00} en todos los pagos salvo el �ltimo pago en
 * efectivo del cobro ({@code §6.2} paso 8).
 */
public record PaymentResponse(
        Integer id,
        PaymentMethod paymentMethod,
        String paymentMethodLabel,
        BigDecimal amountPaidLcu,
        BigDecimal amountPaidFc,
        String referenceNumber,
        BigDecimal changeGivenLcu,
        BigDecimal changeGivenFc) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getPaymentMethod(),
                payment.getPaymentMethod() != null ? payment.getPaymentMethod().getLabel() : null,
                payment.getAmountPaidLcu(),
                payment.getAmountPaidFc(),
                payment.getReferenceNumber(),
                payment.getChangeGivenLcu(),
                payment.getChangeGivenFc());
    }
}
