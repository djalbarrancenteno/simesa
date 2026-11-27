package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * Totales de compras del reporte operativo (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.2}):
 * facturas de compra con {@code emission_date} en el rango; los filtros de cajero y
 * turno no aplican a compras (§11.7 del spec).
 */
public record PurchasesTotalsResponse(
        long invoicesCount,
        BigDecimal totalLcu) {
}