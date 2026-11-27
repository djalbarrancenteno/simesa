package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Cuerpo de entrada de {@code POST /api/auth/login} (CH-M01-03).
 */
public record LoginRequest(
        @NotBlank(message = "El nombre de usuario es obligatorio") String username,
        @NotBlank(message = "La contraseña es obligatoria") String password) {
}
