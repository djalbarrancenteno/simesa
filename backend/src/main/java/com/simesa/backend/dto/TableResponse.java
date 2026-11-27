package com.simesa.backend.dto;

import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.enums.TableStatus;
import java.time.OffsetDateTime;

/**
 * Respuesta de mesa con sector, estado operativo y comanda activa asociada (CH-M03-01, CH-M03-02).
 */
public record TableResponse(
        Integer id,
        Integer sectorId,
        String sectorName,
        String numberIdentifier,
        Integer capacity,
        TableStatus status,
        String statusLabel,
        Boolean isActive,
        Integer activeOrderId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static TableResponse from(DiningTable table, CustomerOrder activeOrder) {
        return new TableResponse(
                table.getId(),
                table.getSector() != null ? table.getSector().getId() : null,
                table.getSector() != null ? table.getSector().getName() : null,
                table.getNumberIdentifier(),
                table.getCapacity(),
                table.getStatus(),
                table.getStatus() != null ? table.getStatus().getLabel() : null,
                table.getIsActive(),
                activeOrder != null ? activeOrder.getId() : null,
                table.getCreatedAt(),
                table.getUpdatedAt());
    }
}
