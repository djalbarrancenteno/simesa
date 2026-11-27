package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * L�nea de precuenta por �tem no anulado de la comanda ({@code MODULO5_BACKEND_SPEC.md §4.3}).
 * <p>
 * {@code unitPrice} es el snapshot base del �tem y {@code modifiersTotal} la suma de los
 * {@code additionalCost} de sus modificadores; {@code lineTotal} =
 * {@code quantity × (unitPrice + modifiersTotal)} ({@code §6.2} paso 1).
 */
public record PrebillItemResponse(
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal modifiersTotal,
        BigDecimal lineTotal) {
}
