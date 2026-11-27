package com.simesa.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Solicitud de conversión de una reserva formal en comanda (Módulo 7, RN-R6).
 * <p>
 * {@code clientUuid} es obligatorio: es la clave de idempotencia de apertura de
 * comandas del M3 (RN-06) y la conversión delega en ese mismo flujo. El nombre del
 * cliente es opcional: por defecto se usa el {@code clientName} de la reserva.
 * Trazabilidad: {@code MODULO7_BACKEND_SPEC.md §4.1}.
 */
public record ConvertReservationRequest(
        @NotNull(message = "El identificador offline de la comanda es obligatorio") UUID clientUuid,
        @NotNull(message = "El número de comensales es obligatorio")
        @Min(value = 1, message = "El número de comensales debe ser mayor o igual a 1")
        Integer dinersCount,
        @Size(max = 150, message = "El nombre del cliente no puede exceder 150 caracteres")
        String clientName,
        @Size(max = 30, message = "La identificación fiscal no puede exceder 30 caracteres")
        String clientTaxId) {
}
