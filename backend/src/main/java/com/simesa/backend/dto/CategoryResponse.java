package com.simesa.backend.dto;

import com.simesa.backend.model.Category;

/**
 * Respuesta de categoría del menú (CH-M02-01).
 * <p>
 * (M4) {@code destinationArea} expone el área asociada (passthrough nullable, RF-18,
 * {@code MODULO4_BACKEND_SPEC.md §4.4.6}); {@code null} = sin área asignada.
 */
public record CategoryResponse(
        Integer id,
        String name,
        String description,
        Boolean isActive,
        String destinationArea) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.getIsActive(),
                category.getDestinationArea());
    }

    /** Constructor de conveniencia retrocompatible (sin área de destino, {@code null}). */
    public CategoryResponse(Integer id, String name, String description, Boolean isActive) {
        this(id, name, description, isActive, null);
    }
}
