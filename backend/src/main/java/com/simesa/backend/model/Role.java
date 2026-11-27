package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Entidad JPA de la tabla `roles` (Diccionario de Datos §2.1).
 * Extiende Auditable para campos UTC consistentes (CH-M01-02).
 */
@Entity
@Table(
    name = "roles",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_roles_name", columnNames = "name")
    }
)
public class Role extends Auditable {

    /** Identificador único autoincremental del rol (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre técnico del rol, valores admitidos: admin, waiter, kitchen, cashier. */
    @Column(name = "name", nullable = false, length = 50)
    private String name;

    /** Descripción detallada de las atribuciones operativas del rol en español (nullable). */
    @Column(name = "description", length = 255)
    private String description;

    public Role() {}

    /** Constructor que delega en Auditable para createdAt, lastModifiedDate, syncStatus. */
    public Role(String name, String description) {
        this.name = name;
        this.description = description;
        // createdAt, lastModifiedDate, syncStatus heredados de Auditable
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}