package com.simesa.backend.dto;

/**
 * Respuesta de {@code POST /api/auth/login}: token JWT y expiración ISO8601 UTC (12 h).
 *
 * @param token     token Bearer firmado
 * @param expiresAt fecha/hora de expiración en formato ISO8601 UTC
 * @param user      datos del usuario autenticado {@code {id, username, fullName, role}}
 */
public record LoginResponse(String token, String expiresAt, AuthUserResponse user) {
}
