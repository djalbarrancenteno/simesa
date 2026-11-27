package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Entidad JPA de la tabla `terminals` (Diccionario de Datos §2.3).
 * Ahora extiende Auditable para campos UTC consistentes y resolución de conflictos (CH-M01-02).
 * El campo created_at heredado de Auditable mantiene el mismo comportamiento @PrePersist.
 * Se elimina el @PrePersis propio para evitar conflictos con la jerarquía @MappedSuperclass.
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
}