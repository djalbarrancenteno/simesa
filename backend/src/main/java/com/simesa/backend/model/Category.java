package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Entidad JPA de la tabla {@code categories} (Diccionario de Datos §3.1).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(
    name = "categories",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_categories_name", columnNames = "name")
    }
)
public class Category extends Auditable {

    /** Identificador único autoincremental de la categoría (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre comercial de la categoría (VARCHAR 100, NOT NULL, UNIQUE). */
    @Column(name = "name", nullable = false, length = 100, unique = true)
    private String name;

    /** Descripción opcional de la categoría (VARCHAR 255, NULL). */
    @Column(name = "description", length = 255)
    private String description;

    /** Estado de visibilidad en el menú (BOOLEAN, NOT NULL, DEFAULT TRUE). */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    /** Área de preparación de despacho asociada (VARCHAR 30, NULL).
     * NULL = sin área asignada: los productos de la categoría caen al default {@code Cocina}.
     * Sirve de valor por defecto del producto (cadena request → categoría → {@code Cocina},
     * {@code MODULO4_BACKEND_SPEC.md §4.4.6}); no se valida contra {@code preparation_areas}
     * (referencia por nombre, decisión {@code MODULO4_BACKEND_SPEC.md §11.3}).
     * Trazabilidad: RF-18, CH-M04-01, {@code MODULO4_BACKEND_SPEC.md §2.3}.
     */
    @Column(name = "destination_area", length = 30)
    private String destinationArea;

    public Category() {}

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

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public String getDestinationArea() {
        return destinationArea;
    }

    public void setDestinationArea(String destinationArea) {
        this.destinationArea = destinationArea;
    }
}
