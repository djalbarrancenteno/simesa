package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de entrada de {@code PUT /api/terminals/{id}} (CH-M01-06).
 * El código no es editable (clave de identificación del dispositivo).
 */
public record UpdateTerminalRequest(
        @NotBlank(message = "El nombre del terminal es obligatorio")
        @Size(max = 100, message = "El nombre del terminal no puede exceder 100 caracteres")
        String name,

        @NotBlank(message = "El área operativa es obligatoria")
        String areaType) {
}
