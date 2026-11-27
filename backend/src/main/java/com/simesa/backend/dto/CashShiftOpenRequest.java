package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/**
 * Solicitud de apertura de turno de caja (RF-34, RN-08).
 * <p>
 * Ambos fondos son opcionales con default {@code 0.00} (diccionario §6.1). El
 * {@code userId} NUNCA se env�a: el servidor lo resuelve del {@code SecurityContext}
 * ({@code MODULO5_BACKEND_SPEC.md §4.1 regla 4}).
 */
public record CashShiftOpenRequest(
        @DecimalMin(value = "0.0", message = "El fondo inicial en moneda local no puede ser negativo")
        BigDecimal initialCashLcu,
        @DecimalMin(value = "0.0", message = "El fondo inicial en divisas no puede ser negativo")
        BigDecimal initialCashFc) {
}
