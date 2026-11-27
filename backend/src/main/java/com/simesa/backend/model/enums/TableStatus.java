package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estados operativos de una mesa física (columna {@code tables.status}).
 * <p>
 * Trazabilidad: RF-11, RF-12, CH-M03-01, CH-M03-02 y reglas de transición §7.1
 * de {@code MODULO3_BACKEND_SPEC.md}. La equivalencia código ↔ etiqueta se
 * documenta en el diccionario de datos §5.6.
 * <p>
 * Decisión ratificada (§3.1 / §11.12): se persiste y serializa el código en
 * inglés y mayúsculas; la etiqueta en español solo se expone en el campo
 * {@code statusLabel} de las respuestas y nunca se almacena.
 */
public enum TableStatus {

    AVAILABLE("Disponible"),
    RESERVED("Reservada"),
    OCCUPIED("Ocupada"),
    TO_BILL("Por cobrar");

    private final String label;

    TableStatus(String label) {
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
    public static TableStatus fromCode(String code) {
        for (TableStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de mesa inválido: " + code);
    }
}
