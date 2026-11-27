package com.simesa.backend.dto;

import java.util.List;

/**
 * Respuesta del lote de sincronización offline (CH-M03-08, §6.4).
 * <p>
 * {@code applied}: clientUuid de comandas creadas/actualizadas; {@code conflicts}: resoluciones
 * de conflictos; {@code serverOrders}: estado del servidor de las comandas del lote;
 * {@code stockAlerts}: alertas RN-05 generadas por ítems aceptados sin stock suficiente.
 */
public record OrderSyncResponse(
        List<String> applied,
        List<OrderSyncConflict> conflicts,
        List<OrderResponse> serverOrders,
        List<StockAlert> stockAlerts) {
}
