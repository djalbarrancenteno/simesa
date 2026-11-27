package com.simesa.backend.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Catálogo de métodos de pago del cobro de una factura (columna
 * {@code payments.payment_method}).
 * <p>
 * Trazabilidad: RF-23, RN-02 (IGTF exclusivamente sobre {@code CASH_FC}),
 * CH-M05-04, {@code MODULO5_BACKEND_SPEC.md §2.5 / §3.1}. La equivalencia
 * código ↔ etiqueta se documenta en el diccionario de datos §5.6 (sustituye
 * los literales {@code 'Efectivo LCU'}, {@code 'Efectivo Divisa'}, … del
 * diccionario §6.4, {@code MODULO5_BACKEND_SPEC.md §11.2}).
 * <p>
 * Decisión ratificada (§3.1): se persiste y serializa el código en inglés y
 * mayúsculas; la etiqueta en español solo se expone en el campo
 * {@code paymentMethodLabel} de las respuestas y nunca se almacena. Los
 * servicios comparan con el enum (p. ej. {@code PaymentMethod.CASH_FC}),
 * nunca con literales de cadena.
 */
public enum PaymentMethod {

    CASH_LCU("Efectivo LCU"),
    CASH_FC("Efectivo Divisa"),
    DEBIT_CARD("Tarjeta Débito"),
    CREDIT_CARD("Tarjeta Crédito"),
    TRANSFER("Transferencia"),
    MOBILE_PAYMENT("Pago Móvil");

    private final String label;

    PaymentMethod(String label) {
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
    public static PaymentMethod fromCode(String code) {
        for (PaymentMethod value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Método de pago inválido: " + code);
    }
}
