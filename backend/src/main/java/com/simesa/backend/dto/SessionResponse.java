package com.simesa.backend.dto;

/**
 * Respuesta de {@code GET /api/auth/session}: usuario de la sesión y cantidad de
 * comandas abiertas (estado {@code Abierta} o {@code Enviada}) a su cargo (RF-05).
 */
public record SessionResponse(AuthUserResponse user, long openOrders) {
}
