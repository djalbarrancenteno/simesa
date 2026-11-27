package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estados del ciclo de vida de una reserva formal (columna {@code reservations.status}).
 * <p>
 * Trazabilidad: Módulo 7 (Fase 7.1), {@code MODULO7_BACKEND_SPEC.md §2.2}. La
 * equivalencia código ↔ etiqueta se documenta en el diccionario de datos §8.1.
 * <p>
 * Patrón ratificado (M3 §11.12): se persiste y serializa el código en inglés y
 * mayúsculas; la etiqueta en español solo se expone en el campo {@code statusLabel}
 * de las respuestas y nunca se almacena.
 */
public enum ReservationStatus {

    ACTIVE("Activa"),
    FULFILLED("Cumplida"),
    CANCELLED("Cancelada");

    private final String label;

    ReservationStatus(String label) {
        this.label = label;
    }

    /** Código persistido y serializado en JSON (nombre del enum, en inglés). */
    @JsonValue
    public String getCode() {
        return name();
    }

    /** Etiqueta funcional en español; no se persiste (diccionario §8.1). */
    public String getLabel() {
        return label;
    }

    /**
     * Deserialización estricta: solo acepta el código exacto en mayúsculas.
     * No se aplica {@code trim()} ni {@code toUpperCase()}; un valor distinto
     * produce {@link IllegalArgumentException} y el manejador global responde 400.
     */
    @JsonCreator
    public static ReservationStatus fromCode(String code) {
        for (ReservationStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de reserva inválido: " + code);
    }
}
