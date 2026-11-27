package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud de creación o actualización de un área de preparación (RF-18, CH-M04-01).
 * <p>
 * Trazabilidad: {@code MODULO4_BACKEND_SPEC.md §4.2.2 / §4.5.3}. El nombre es único contra
 * todas las filas (incluidas las inactivas); {@code description} es opcional (nullable) e
 * {@code isActive} toma el valor {@code true} por defecto cuando el request la omite.
 */
public record PreparationAreaRequest(
        @NotBlank(message = "El nombre del área es obligatorio")
        @Size(max = 100, message = "El nombre no puede exceder 100 caracteres")
        String name,
        @Size(max = 255, message = "La descripción no puede exceder 255 caracteres")
        String description,
        Boolean isActive) {
}
