package com.simesa.backend.dto;

import com.simesa.backend.model.Category;

/**
 * Respuesta de categoría del menú (CH-M02-01).
 */
public record CategoryResponse(
        Integer id,
        String name,
        String description,
        Boolean isActive) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.getIsActive());
    }
}
