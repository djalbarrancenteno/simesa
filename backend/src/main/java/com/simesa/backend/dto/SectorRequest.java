package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud de creación o actualización de un sector (CH-M03-01, RF-11).
 * <p>
 * El identificador del sector se resuelve por ruta: {@code PUT /api/sectors/{id}}.
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.2}.
 */
public record SectorRequest(
        @NotBlank(message = "El nombre del sector es obligatorio")
        @Size(max = 100, message = "El nombre del sector no puede exceder 100 caracteres")
        String name) {
}
