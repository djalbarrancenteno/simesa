package com.simesa.backend.dto;

import com.simesa.backend.model.CustomerOrder;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Comanda de la cola KDS: vista cronológica FIFO por {@code sentAt}
 * (RF-19, RF-20, CH-M04-03, {@code MODULO4_BACKEND_SPEC.md §4.3.1 / §4.5.2}).
 * <p>
 * {@code tableNumber} mapea {@code DiningTable.numberIdentifier} (literal del contrato KDS,
 * decisión {@code MODULO4_BACKEND_SPEC.md §11.12}: la clave compacta solo existe en los DTO
 * del KDS). {@code sentAt} siempre está presente en la cola (sello de transmisión §2.4).
 */
public record KdsQueueOrderResponse(
        Integer orderId,
        String tableNumber,
        String sectorName,
        Integer dinersCount,
        String waiterName,
        OffsetDateTime sentAt,
        List<KdsQueueItemResponse> items) {

    public static KdsQueueOrderResponse from(CustomerOrder order, List<KdsQueueItemResponse> items) {
        return new KdsQueueOrderResponse(
                order.getId(),
                order.getTable() != null ? order.getTable().getNumberIdentifier() : null,
                order.getTable() != null && order.getTable().getSector() != null
                        ? order.getTable().getSector().getName()
                        : null,
                order.getDinersCount(),
                order.getUser() != null ? order.getUser().getFullName() : null,
                order.getSentAt(),
                items);
    }
}
