package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Acciones sobre el inventario al anular una factura (columna
 * {@code void_invoices.inventory_action}).
 * <p>
 * Trazabilidad: RF-35, RN-07, CH-M05-06, {@code MODULO5_BACKEND_SPEC.md §2.6 / §3.1}.
 * La equivalencia código ↔ etiqueta se documenta en el diccionario de datos §5.6
 * (sustituye los literales {@code 'reintegrate'}/{@code 'waste'} del diccionario
 * §6.5, {@code MODULO5_BACKEND_SPEC.md §11.2}).
 * <p>
 * Decisión ratificada (§3.1): se persiste y serializa el código en inglés y
 * mayúsculas; la etiqueta en español solo se expone en el campo
 * {@code inventoryActionLabel} de las respuestas y nunca se almacena.
 */
public enum InventoryAction {

    REINTEGRATE("Reintegrar"),
    WASTE("Merma");

    private final String label;

    InventoryAction(String label) {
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
    public static InventoryAction fromCode(String code) {
        for (InventoryAction value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Acción de inventario inválida: " + code);
    }
}
