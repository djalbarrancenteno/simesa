package com.simesa.backend.dto;

/**
 * Respuesta genérica de confirmación: {@code {"message": "..."}}.
 * Usada por {@code POST /api/auth/logout} y {@code POST /api/users/{id}/password}.
 */
public record MessageResponse(String message) {
}
