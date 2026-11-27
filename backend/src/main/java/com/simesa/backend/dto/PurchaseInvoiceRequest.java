package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Solicitud de registro de factura de compra con sus detalles (CH-M02-08, RF-27).
 * El usuario registrador se resuelve del contexto de seguridad (auditoría).
 */
public record PurchaseInvoiceRequest(
        @NotNull(message = "El proveedor es obligatorio") Integer supplierId,
        @NotBlank(message = "El número de factura es obligatorio") String invoiceNumber,
        @NotNull(message = "La fecha de emisión es obligatoria") LocalDate emissionDate,
        @NotNull(message = "El monto total es obligatorio")
        @Positive(message = "El monto total debe ser mayor a cero") BigDecimal totalAmount,
        @NotNull(message = "Los detalles son obligatorios")
        @NotEmpty(message = "Debe incluir al menos un detalle")
        List<PurchaseDetailRequest> details) {
}
