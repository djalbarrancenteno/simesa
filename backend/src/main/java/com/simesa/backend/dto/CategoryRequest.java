package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud de creación o actualización de una categoría del menú (CH-M02-01).
 * <p>
 * (M4) {@code destinationArea} asocia la categoría a un área de preparación (RF-18,
 * {@code MODULO4_BACKEND_SPEC.md §4.4.6}): passthrough nullable, sin validación contra
 * {@code preparation_areas} (decisión §11.3). {@code null} = sin área asignada.
 */
public record CategoryRequest(
        @NotBlank(message = "El nombre de la categoría es obligatorio") String name,
        String description,
        Boolean isActive,
        @Size(max = 30, message = "El área de destino no puede exceder 30 caracteres") String destinationArea) {

    /** Constructor de conveniencia retrocompatible (sin área de destino, {@code null}). */
    public CategoryRequest(String name, String description, Boolean isActive) {
        this(name, description, isActive, null);
    }
}
