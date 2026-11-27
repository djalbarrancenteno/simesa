package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de entrada de {@code POST /api/users} (CH-M01-05).
 * Longitudes según Diccionario de Datos §2.2: username ≤ 50, full_name ≤ 150.
 */
public record CreateUserRequest(
        @NotBlank(message = "El nombre de usuario es obligatorio")
        @Size(max = 50, message = "El nombre de usuario no puede exceder 50 caracteres")
        String username,

        @NotBlank(message = "La contraseña es obligatoria")
        String password,

        @NotBlank(message = "El nombre completo es obligatorio")
        @Size(max = 150, message = "El nombre completo no puede exceder 150 caracteres")
        String fullName,

        @NotBlank(message = "El rol es obligatorio")
        String role) {
}
