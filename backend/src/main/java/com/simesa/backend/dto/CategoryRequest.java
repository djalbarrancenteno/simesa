package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Solicitud de creación o actualización de una categoría del menú (CH-M02-01).
 */
public record CategoryRequest(
        @NotBlank(message = "El nombre de la categoría es obligatorio") String name,
        String description,
        Boolean isActive) {
}
