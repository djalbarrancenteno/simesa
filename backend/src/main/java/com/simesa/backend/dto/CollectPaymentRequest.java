package com.simesa.backend.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Solicitud de cobro de una comanda en PREBILL (RF-23, RF-24, RN-08;
 * {@code MODULO5_BACKEND_SPEC.md §4.4}).
 * <p>
 * M�ximo 10 pagos (l�mite defensivo, §11.22). {@code changeCurrency} opcional
 * ({@code "LCU"} | {@code "FC"}, default: la moneda del �ltimo pago en efectivo,
 * §11.8); el vuelto lo calcula y registra el servidor. {@code clientName} /
 * {@code clientTaxId} opcionales: el servidor resuelve request → comanda →
 * {@code "Consumidor final"}/{@code "-"} (§11.7).
 * <p>
 * Nunca acepta {@code sequentialNumber}, {@code emissionDate} ni {@code exchangeRate}
 * (RN-03; sello de tasa §11.15): el DTO no los define y Jackson ignora propiedades
 * desconocidas.
 */
public record CollectPaymentRequest(
        @NotEmpty(message = "Debe indicar al menos un método de pago")
        @Size(max = 10, message = "El número de pagos excede el máximo de 10")
        List<PaymentRequestItem> payments,
        @Size(max = 150, message = "El nombre del cliente no puede exceder 150 caracteres")
        String clientName,
        @Size(max = 30, message = "La identificación fiscal no puede exceder 30 caracteres")
        String clientTaxId,
        String changeCurrency) {
}
