package com.simesa.backend.dto;

import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.InvoiceDetail;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.VoidInvoice;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Respuesta del comprobante administrativo de venta ({@code MODULO5_BACKEND_SPEC.md §4.5.2}).
 * <p>
 * {@code sequentialNumber} ({@code FAC-NNNNNN}) y {@code exchangeRate} (sello de la tasa
 * usada en la emisi�n, decisi�n ratificada §11.15) son <b>solo lectura</b>: asignados y
 * sellados por el servidor, nunca aceptados del cliente. {@code voided} y los campos de
 * anulaci�n ({@code noteSequentialNumber}, {@code voidReason}, {@code voidInventoryAction},
 * {@code voidedAt}, {@code voidedByUserId}) se derivan de {@code void_invoices}
 * (no son columnas de {@code invoices}).
 */
public record InvoiceResponse(
        Integer id,
        String sequentialNumber,
        Integer orderId,
        String tableNumberIdentifier,
        Integer cashShiftId,
        String cashierName,
        OffsetDateTime emissionDate,
        String clientName,
        String clientTaxId,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal igtfAmount,
        BigDecimal totalAmount,
        BigDecimal exchangeRate,
        List<InvoiceDetailResponse> details,
        List<PaymentResponse> payments,
        boolean voided,
        String noteSequentialNumber,
        String voidReason,
        String voidInventoryAction,
        OffsetDateTime voidedAt,
        Integer voidedByUserId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** F�brica completa desde la factura, sus l�neas/pagos y la nota de anulaci�n (si existe). */
    public static InvoiceResponse from(Invoice invoice,
                                       List<InvoiceDetail> details,
                                       List<Payment> payments,
                                       VoidInvoice voidInvoice) {
        List<InvoiceDetailResponse> detailResponses = details == null ? List.of() : details.stream()
                .sorted(Comparator.comparing(InvoiceDetail::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(detail -> new InvoiceDetailResponse(
                        detail.getId(),
                        detail.getProductName(),
                        detail.getQuantity(),
                        detail.getUnitPrice(),
                        detail.getSubtotal()))
                .toList();
        List<PaymentResponse> paymentResponses = payments == null ? List.of() : payments.stream()
                .sorted(Comparator.comparing(Payment::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(PaymentResponse::from)
                .toList();
        boolean voided = voidInvoice != null;
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getSequentialNumber(),
                invoice.getOrder() != null ? invoice.getOrder().getId() : null,
                invoice.getOrder() != null && invoice.getOrder().getTable() != null
                        ? invoice.getOrder().getTable().getNumberIdentifier()
                        : null,
                invoice.getCashShift() != null ? invoice.getCashShift().getId() : null,
                invoice.getCashShift() != null && invoice.getCashShift().getUser() != null
                        ? invoice.getCashShift().getUser().getFullName()
                        : null,
                invoice.getEmissionDate(),
                invoice.getClientName(),
                invoice.getClientTaxId(),
                invoice.getSubtotal(),
                invoice.getTaxAmount(),
                invoice.getIgtfAmount(),
                invoice.getTotalAmount(),
                invoice.getExchangeRate(),
                detailResponses,
                paymentResponses,
                voided,
                voided ? voidInvoice.getSequentialNumber() : null,
                voided ? voidInvoice.getReason() : null,
                voided && voidInvoice.getInventoryAction() != null
                        ? voidInvoice.getInventoryAction().name()
                        : null,
                voided ? voidInvoice.getCreatedAt() : null,
                voided && voidInvoice.getUser() != null ? voidInvoice.getUser().getId() : null,
                invoice.getCreatedAt(),
                invoice.getUpdatedAt());
    }
}
