package com.simesa.backend.dto;

import com.simesa.backend.model.PurchaseInvoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta de factura de compra con sus detalles (CH-M02-08, RF-27).
 */
public record PurchaseInvoiceResponse(
        Integer id,
        Integer supplierId,
        String supplierName,
        String invoiceNumber,
        LocalDate emissionDate,
        BigDecimal totalAmount,
        Integer userId,
        List<PurchaseDetailResponse> details) {

    public static PurchaseInvoiceResponse from(PurchaseInvoice invoice,
                                               String supplierName,
                                               Integer userId,
                                               List<PurchaseDetailResponse> details) {
        return new PurchaseInvoiceResponse(
                invoice.getId(),
                invoice.getSupplier().getId(),
                supplierName,
                invoice.getInvoiceNumber(),
                invoice.getEmissionDate(),
                invoice.getTotalAmount(),
                userId,
                details);
    }
}
