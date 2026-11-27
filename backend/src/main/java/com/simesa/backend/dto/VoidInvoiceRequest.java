package com.simesa.backend.dto;

import com.simesa.backend.model.enums.InventoryAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Solicitud de anulación de factura (RF-35, {@code MODULO5_BACKEND_SPEC.md §4.6}).
 * <p>
 * Solo el Administrador puede anular ({@code @PreAuthorize} en el controlador). La nota
 * de anulaci�n emite su correlativo propio {@code ANU-%06d} asignado por el servidor
 * (§11.16): el request nunca acepta numeraci�n.
 */
public record VoidInvoiceRequest(
        @NotBlank(message = "El motivo de anulación es obligatorio")
        String reason,
        @NotNull(message = "La acción sobre el inventario es obligatoria")
        InventoryAction inventoryAction) {
}
