package com.simesa.backend.dto;

import com.simesa.backend.model.enums.OrderStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * Respuesta de precuenta calculada (RF-21, {@code MODULO5_BACKEND_SPEC.md §4.3}).
 * <p>
 * Vista calculada que <b>no se persiste</b> (la persistencia es el estado {@code PREBILL}
 * de la comanda). {@code igtfAmount} es siempre {@code 0.00}: el IGTF depende de los
 * pagos en efectivo divisas del cobro (RN-02, {@code §6.2} paso 5) y en precuenta solo
 * se expone la al�cuota {@code igtfRate} de forma informativa. Los equivalentes FC son
 * informativos (monto LCU / exchangeRate, 2 dec HALF_UP, {@code §11.25}).
 */
public record PrebillResponse(
        Integer orderId,
        String tableNumberIdentifier,
        Integer dinersCount,
        String clientName,
        String clientTaxId,
        List<PrebillItemResponse> items,
        BigDecimal subtotal,
        BigDecimal taxRate,
        BigDecimal taxAmount,
        BigDecimal igtfRate,
        BigDecimal igtfAmount,
        BigDecimal totalAmount,
        BigDecimal exchangeRate,
        BigDecimal subtotalFc,
        BigDecimal taxAmountFc,
        BigDecimal totalAmountFc,
        CompanyResponse company,
        OrderStatus status,
        String statusLabel) {
}
