package com.simesa.backend.dto;

import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.enums.ReservationStatus;

import java.time.OffsetDateTime;

/**
 * Respuesta de una reserva formal (Módulo 7, Fase 7.1).
 * <p>
 * {@code tableNumberIdentifier} se resuelve desde la mesa asociada (solo lectura).
 * El estado se serializa como código en inglés ({@code status}) y la etiqueta en
 * español se expone en {@code statusLabel}, nunca persistida (patrón M3 §11.12).
 * Trazabilidad: {@code MODULO7_BACKEND_SPEC.md §4.1}.
 */
public record ReservationResponse(
        Integer id,
        Integer tableId,
        String tableNumberIdentifier,
        String clientName,
        String clientPhone,
        OffsetDateTime reservationTime,
        ReservationStatus status,
        String statusLabel,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getTable() != null ? reservation.getTable().getId() : null,
                reservation.getTable() != null ? reservation.getTable().getNumberIdentifier() : null,
                reservation.getClientName(),
                reservation.getClientPhone(),
                reservation.getReservationTime(),
                reservation.getStatus(),
                reservation.getStatus() != null ? reservation.getStatus().getLabel() : null,
                reservation.getCreatedAt(),
                reservation.getUpdatedAt());
    }
}
