package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de entrada de {@code POST /api/terminals} (CH-M01-06).
 * Longitudes según Diccionario de Datos §2.3: code ≤ 50, name ≤ 100,
 * areaType ∈ {Sala, Cocina, Barra, Caja}.
 */
public record CreateTerminalRequest(
        @NotBlank(message = "El código del terminal es obligatorio")
        @Size(max = 50, message = "El código del terminal no puede exceder 50 caracteres")
        String code,

        @NotBlank(message = "El nombre del terminal es obligatorio")
        @Size(max = 100, message = "El nombre del terminal no puede exceder 100 caracteres")
        String name,

        @NotBlank(message = "El área operativa es obligatoria")
        String areaType) {
}
