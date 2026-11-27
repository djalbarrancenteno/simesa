package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de entrada de {@code POST /api/users/{id}/password} (CH-M01-05).
 */
public record ChangePasswordRequest(
        @NotBlank(message = "La nueva contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede exceder 72 caracteres")
        String newPassword) {
}
