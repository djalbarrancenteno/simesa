package com.simesa.backend.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de entrada de {@code POST /api/terminals/{id}/authorization} (CH-M01-06):
 * autorización o baja de habilitación del terminal.
 */
public record AuthorizationRequest(
        @NotNull(message = "El estado de autorización es obligatorio") Boolean authorized) {
}
