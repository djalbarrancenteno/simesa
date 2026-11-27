package com.simesa.backend.dto;

import com.simesa.backend.model.Sector;
import java.time.OffsetDateTime;

/**
 * Respuesta de sector con el conteo de mesas asociadas (incluidas inactivas) (CH-M03-01).
 */
public record SectorResponse(
        Integer id,
        String name,
        Integer tablesCount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static SectorResponse from(Sector sector, long tablesCount) {
        return new SectorResponse(
                sector.getId(),
                sector.getName(),
                (int) tablesCount,
                sector.getCreatedAt(),
                sector.getUpdatedAt());
    }
}
