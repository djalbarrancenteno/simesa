package com.simesa.backend.dto;

import com.simesa.backend.model.PreparationArea;

import java.time.OffsetDateTime;

/**
 * Respuesta de área de preparación con el conteo de categorías asociadas (RF-18, CH-M04-01).
 * <p>
 * {@code categoriesCount} cuenta las categorías cuyo {@code destinationArea} coincide con el
 * nombre del área, incluidas las inactivas (patrón análogo a {@code tablesCount} de sectores,
 * {@code MODULO4_BACKEND_SPEC.md §4.2.1}).
 */
public record PreparationAreaResponse(
        Integer id,
        String name,
        String description,
        Boolean isActive,
        Integer categoriesCount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static PreparationAreaResponse from(PreparationArea area, long categoriesCount) {
        return new PreparationAreaResponse(
                area.getId(),
                area.getName(),
                area.getDescription(),
                area.getIsActive(),
                (int) categoriesCount,
                area.getCreatedAt(),
                area.getUpdatedAt());
    }
}
