package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Entidad JPA de la tabla {@code preparation_areas} (Diccionario de Datos §5.7).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 * <p>
 * Catálogo de áreas de despacho activas administrado por el rol admin (RF-18, CH-M04-01,
 * {@code MODULO4_BACKEND_SPEC.md §2.2}). Los nombres sembrados coinciden deliberadamente
 * con los valores ya usados por {@code products.destination_area} y
 * {@code order_items.destination_area}: la asociación es por nombre (String), sin FK
 * entrantes ni salientes (decisión {@code MODULO4_BACKEND_SPEC.md §11.2}); la integridad
 * se custodia en los endpoints de administración (renombre/eliminación con referencias
 * devuelven {@code 409}, {@code MODULO4_BACKEND_SPEC.md §4.2.3 / §4.2.4}).
 */
@Entity
@Table(
    name = "preparation_areas",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_preparation_areas_name", columnNames = "name")
    }
)
public class PreparationArea extends Auditable {

    /** Identificador único autoincremental del área de preparación (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre único del área (VARCHAR 100, NOT NULL, UNIQUE {@code uk_preparation_areas_name}).
     * La unicidad cubre todas las filas, incluidas las inactivas (§4.2.2).
     */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** Descripción opcional del área (VARCHAR 255, NULL). */
    @Column(name = "description", length = 255)
    private String description;

    /** Habilitación operativa del área (BOOLEAN, NOT NULL, DEFAULT TRUE).
     * Bajar {@code isActive} no oculta ítems en vuelo ({@code MODULO4_BACKEND_SPEC.md §11.3}).
     */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    public PreparationArea() {}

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
}
