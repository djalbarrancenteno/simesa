package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Entidad JPA de la tabla {@code sectors} (Diccionario de Datos §5.1).
 * Agrupa las mesas del restaurante por zonas físicas (Salón Principal, Terraza, VIP).
 * <p>
 * Trazabilidad: RF-11, CH-M03-01, {@code MODULO3_BACKEND_SPEC.md §2.3}.
 * No define {@code is_active}: su baja es física y solo se permite cuando no
 * tiene mesas asociadas (ON DELETE RESTRICT desde {@code tables}).
 */
@Entity
@Table(
    name = "sectors",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_sectors_name", columnNames = "name")
    }
)
public class Sector extends Auditable {

    /** Identificador único autoincremental del sector (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre descriptivo del sector (VARCHAR 100, NOT NULL, UNIQUE). */
    @Column(name = "name", nullable = false, length = 100, unique = true)
    private String name;

    public Sector() {}

    public Sector(String name) {
        this.name = name;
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
}
