package com.simesa.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Solicitud de cierre/arqueo de turno de caja (RF-34, diccionario §6.1).
 * <p>
 * {@code finalCountedCash} es el efectivo contado f�sicamente, registrado en un solo
 * campo, en Bol�vares (decisi�n congelada #8, {@code MODULO5_BACKEND_SPEC.md §11.14});
 * el conteo en divisas no se persiste y el esperado FC se devuelve como referencia
 * informativa del acta.
 */
public record CashShiftCloseRequest(
        @NotNull(message = "El efectivo contado es obligatorio")
        @DecimalMin(value = "0.0", message = "El efectivo contado no puede ser negativo")
        BigDecimal finalCountedCash) {
}
