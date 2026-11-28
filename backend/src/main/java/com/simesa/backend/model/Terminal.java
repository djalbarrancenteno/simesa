package com.simesa.backend.model;

import com.simesa.backend.model.enums.TerminalStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Entidad JPA de la tabla `terminals` (Diccionario de Datos §2.3).
 * Ahora extiende Auditable para campos UTC consistentes y resolución de conflictos (CH-M01-02).
 * El campo created_at heredado de Auditable mantiene el mismo comportamiento @PrePersist.
 * Se elimina el @PrePersis propio para evitar conflictos con la jerarquía @MappedSuperclass.
 * <p>
 * (RF-04, 27-11-2026) {@code connectionStatus} marca la conexión REAL del dispositivo:
 * por defecto {@code DISCONNECTED}; a {@code CONNECTED} solo se pasa con el latido
 * autenticado de un dispositivo ({@code TerminalService.heartbeat}).
 */
@Entity
@Table(
    name = "terminals",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_terminals_code", columnNames = "code")
    }
)
public class Terminal extends Auditable {

    /** Identificador único autoincremental del terminal (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Código único o serial de identificación del dispositivo (VARCHAR 50, NOT NULL, UNIQUE). */
    @Column(name = "code", nullable = false, length = 50)
    private String code;

    /** Nombre descriptivo del terminal (ej. Tablet Salón 01, KDS Cocina Principal). */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /**
     * Área operativa asignada (VARCHAR 30, NOT NULL).
     * Valores admitidos: Sala, Cocina, Barra, Caja.
     */
    @Column(name = "area_type", nullable = false, length = 30)
    private String areaType;

    /** Estado de autorización para operar transacciones en el sistema (default FALSE). */
    @Column(name = "is_authorized", nullable = false)
    private Boolean isAuthorized = false;

    /**
     * Estado de conexión del dispositivo (RF-04): todo terminal inicia
     * {@code DISCONNECTED} y solo pasa a {@code CONNECTED} mediante el latido
     * autenticado real de un dispositivo ({@code POST /api/terminals/{code}/heartbeat}).
     * No existe desconexión por timeout/logout porque ninguna spec la define.
     * <p>
     * La columna admite {@code NULL} solo por la migración {@code ddl-auto=update}
     * de filas preexistentes; el getter defensivo las normaliza a
     * {@code DISCONNECTED} (ningún terminal preexistente queda «conectado»).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "connection_status")
    private TerminalStatus connectionStatus = TerminalStatus.DISCONNECTED;

    /** Marca de tiempo UTC de registro del terminal (heredado de Auditable). */
    // createdAt heredado de Auditable - NO duplicar

    public Terminal() {}

    /** Constructor que delega en Auditable para createdAt, lastModifiedDate, syncStatus. */
    public Terminal(String code, String name, String areaType) {
        this.code = code;
        this.name = name;
        this.areaType = areaType;
        // createdAt, lastModifiedDate, syncStatus heredados de Auditable
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAreaType() {
        return areaType;
    }

    public void setAreaType(String areaType) {
        this.areaType = areaType;
    }

    public Boolean getIsAuthorized() {
        return isAuthorized;
    }

    public void setIsAuthorized(Boolean isAuthorized) {
        this.isAuthorized = isAuthorized;
    }

    /**
     * Estado de conexión (normalizado): filas migradas con {@code NULL} se leen
     * como {@code DISCONNECTED} — nunca como conectadas.
     */
    public TerminalStatus getConnectionStatus() {
        return connectionStatus == null ? TerminalStatus.DISCONNECTED : connectionStatus;
    }

    public void setConnectionStatus(TerminalStatus connectionStatus) {
        this.connectionStatus = connectionStatus;
    }
}