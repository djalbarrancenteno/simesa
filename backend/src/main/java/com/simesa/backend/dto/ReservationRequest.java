package com.simesa.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * Solicitud de creación o actualización de una reserva formal (Módulo 7, Fase 7.1).
 * <p>
 * Trazabilidad: {@code MODULO7_BACKEND_SPEC.md §4.1}. La vigencia futura de
 * {@code reservationTime} (RN-R1) se valida en el servicio contra la hora del
 * servidor (UTC), no aquí.
 */
public record ReservationRequest(
        @NotNull(message = "La mesa es obligatoria") Integer tableId,
        @NotBlank(message = "El nombre del cliente es obligatorio")
        @Size(max = 150, message = "El nombre del cliente no puede exceder 150 caracteres")
        String clientName,
        @Size(max = 30, message = "El teléfono de contacto no puede exceder 30 caracteres")
        String clientPhone,
        @NotNull(message = "La fecha y hora de la reserva es obligatoria")
        OffsetDateTime reservationTime) {
}
