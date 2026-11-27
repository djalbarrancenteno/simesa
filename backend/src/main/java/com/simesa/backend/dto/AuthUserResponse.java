package com.simesa.backend.dto;

import com.simesa.backend.model.User;

/**
 * Usuario autenticado en respuestas de autenticación (login y sesión).
 * Formato congelado del contrato: {@code {id, username, fullName, role}}.
 */
public record AuthUserResponse(
        Integer id,
        String username,
        String fullName,
        String role) {

    public static AuthUserResponse from(User user) {
        return new AuthUserResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole().getName());
    }
}
