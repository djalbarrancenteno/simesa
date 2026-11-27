package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estados de despacho KDS de una línea de comanda (columna {@code order_items.status}).
 * <p>
 * Trazabilidad: RF-16, RF-17, CH-M03-06, CH-M03-07 y reglas de transición §7.3
 * de {@code MODULO3_BACKEND_SPEC.md}; transiciones de cocina habilitadas por el
 * Módulo 4: RF-28, CH-M04-03, {@code MODULO4_BACKEND_SPEC.md §7.3/§7.4}.
 * <p>
 * En M3 solo se permitían las transiciones {@code READY→DELIVERED} y
 * {@code *→CANCELLED}. Desde el Módulo 4 (Fase 4.1), {@code PENDING→PREPARING} y
 * {@code PREPARING→READY} están habilitadas y son ejecutadas por
 * {@code ROLE_kitchen}/admin sobre {@code PATCH /api/orders/{id}/items/{itemId}}
 * con la comanda en {@code SENT}. El paso a {@code PREPARING} deduce las
 * existencias en la misma transición (compuestos por línea de receta sobre
 * {@code supplies.stock_current}; simples directamente sobre
 * {@code products.stock_current}) y libera las reservas de
 * {@code supply_reservations} (RF-19).
 */
public enum ItemStatus {

    PENDING("Pendiente"),
    PREPARING("En Preparación"),
    READY("Listo para Servir"),
    DELIVERED("Entregado"),
    CANCELLED("Anulado");

    private final String label;

    ItemStatus(String label) {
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
    public static ItemStatus fromCode(String code) {
        for (ItemStatus value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Estado de ítem inválido: " + code);
    }
}
