package com.simesa.backend.dto;

import java.math.BigDecimal;

/**
 * L�nea facturada del comprobante administrativo de venta
 * ({@code MODULO5_BACKEND_SPEC.md §4.5.2}). Snapshot inmutable: nunca se recalcula.
 */
public record InvoiceDetailResponse(
        Integer id,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal) {
}
