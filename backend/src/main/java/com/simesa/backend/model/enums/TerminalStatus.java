package com.simesa.backend.model.enums;

/**
 * Estado de conexión de un terminal (RF-04, complemento operativo del acta de
 * completitud IEEE 830 del 27-11-2026).
 * <p>
 * El diccionario de datos §2.3 define la autorización ({@code is_authorized})
 * pero no la conexión; este enum cubre el requisito de que <b>ningún terminal
 * nazca conectado</b> y de que la conexión solo pueda originarla un dispositivo
 * real mediante el latido autenticado {@code POST /api/terminals/{code}/heartbeat}.
 * Persistencia y serialización con el código en inglés mayúsculas (patrón M3
 * §11.12); la etiqueta en español es solo para presentación.
 */
public enum TerminalStatus {

    /** Terminal sin dispositivo operando: valor por defecto de todo registro. */
    DISCONNECTED("DESCONECTADO", "Desconectado"),

    /** Terminal con dispositivo real autenticado operando (latido vigente). */
    CONNECTED("CONECTADO", "Conectado");

    /** Código persistido y serializado (convención M3 §11.12). */
    private final String code;

    /** Etiqueta en español solo para presentación (statusLabel). */
    private final String label;

    TerminalStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}
