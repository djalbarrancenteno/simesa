package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de entrada de {@code PUT /api/users/{id}} (CH-M01-05).
 * La baja de usuario se realiza con {@code active = false} (sin borrado físico, FK RESTRICT).
 */
public record UpdateUserRequest(
        @NotBlank(message = "El nombre completo es obligatorio")
        @Size(max = 150, message = "El nombre completo no puede exceder 150 caracteres")
        String fullName,

        @NotBlank(message = "El rol es obligatorio")
        String role,

        @NotNull(message = "El estado activo es obligatorio")
        Boolean active) {
}
