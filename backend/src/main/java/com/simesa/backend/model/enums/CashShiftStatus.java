package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estados del ciclo de vida de un turno de caja (columna {@code cash_shifts.status}).
 * <p>
 * Trazabilidad: RF-34, RN-08, CH-M05-01, {@code MODULO5_BACKEND_SPEC.md §2.2 / §3.1}.
 * La equivalencia código ↔ etiqueta se documenta en el diccionario de datos §5.6
 * (sustituye el literal {@code 'Abierto'}/{@code 'Cerrado'} del diccionario §6.1,
 * {@code MODULO5_BACKEND_SPEC.md §11.2}).
 * <p>
 * Decisión ratificada (§3.1): se persiste y serializa el código en inglés y
 * mayúsculas; la etiqueta en español solo se expone en el campo
 * {@code statusLabel} de las respuestas y nunca se almacena.
 */
public enum CashShiftStatus {

    OPEN("Abierto"),
    CLOSED("Cerrado");

    private final String label;

    CashShiftStatus(String label) {
        this.label = label;
    }

    /** Código persistido y serializado en JSON (nombre del enum, en inglés). */
    @JsonValue
    public String getCode() {
        return name();
    }

    /** Etiqueta funcional en español; no se persiste (diccionario §5.6). */
    public String getLabel() {
        return label;
    }

    /**
     * Deserialización estricta: solo acepta el código exacto en mayúsculas.
     * No se aplica {@code trim()} ni {@code toUpperCase()}; un valor distinto
     * produce {@link IllegalArgumentException} y el manejador global responde 400.
     */
    @JsonCreator
    public static CashShiftStatus fromCode(String code) {
        for (CashShiftStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de turno de caja inválido: " + code);
    }
}
