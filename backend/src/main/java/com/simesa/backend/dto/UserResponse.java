package com.simesa.backend.dto;

import com.simesa.backend.model.User;

import java.time.OffsetDateTime;

/**
 * Usuario según el contrato congelado de gestión de usuarios (CH-M01-05):
 * {@code {id, username, fullName, role, active, createdAt}}.
 */
public record UserResponse(
        Integer id,
        String username,
        String fullName,
        String role,
        Boolean active,
        OffsetDateTime createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole().getName(),
                user.getIsActive(),
                user.getCreatedAt());
    }
}
