package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estados del ciclo de vida de una comanda (columna {@code orders.status}).
 * <p>
 * Trazabilidad: RF-13, RF-21, RN-01, RN-06, CH-M03-03, CH-M03-07 y matriz de
 * transiciones §7.2 de {@code MODULO3_BACKEND_SPEC.md}. La equivalencia
 * código ↔ etiqueta se documenta en el diccionario de datos §5.6.
 */
public enum OrderStatus {

    OPEN("Abierta"),
    SENT("Enviada"),
    PREBILL("Precuenta"),
    PAID("Cobrada"),
    CANCELLED("Anulada");

    private final String label;

    OrderStatus(String label) {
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
    public static OrderStatus fromCode(String code) {
        for (OrderStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de comanda inválido: " + code);
    }
}
