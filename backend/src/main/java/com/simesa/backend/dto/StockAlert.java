package com.simesa.backend.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Alerta de stock generada por ítems aceptados en sincronización offline (RN-05, §6.5).
 * <p>
 * En modo offline el ítem se acepta y se registra la alerta; la comanda no se bloquea.
 */
public record StockAlert(
        UUID orderClientUuid,
        Integer productId,
        String productName,
        BigDecimal required,
        BigDecimal available,
        String message) {
}
