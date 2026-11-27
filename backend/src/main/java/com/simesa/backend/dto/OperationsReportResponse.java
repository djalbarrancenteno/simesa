package com.simesa.backend.dto;

import java.util.List;

/**
 * Respuesta del reporte operativo consolidado (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.2}):
 * ventas sin anuladas, anulaciones, pagos por método (orden del catálogo) y compras.
 * Los filtros se devuelven tal como fueron solicitados.
 */
public record OperationsReportResponse(
        String from,
        String to,
        Integer userId,
        Integer cashShiftId,
        SalesTotalsResponse sales,
        VoidsTotalsResponse voids,
        List<PaymentMethodBreakdownResponse> paymentsByMethod,
        PurchasesTotalsResponse purchases) {
}