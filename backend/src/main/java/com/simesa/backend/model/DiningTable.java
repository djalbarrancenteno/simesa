package com.simesa.backend.model;

import com.simesa.backend.model.enums.TableStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Entidad JPA de la tabla {@code `tables`} (Diccionario de Datos §5.2).
 * <p>
 * Decision ratificada en {@code MODULO3_BACKEND_SPEC.md §2.2 / §11.2}: el nombre de
 * tabla es la palabra reservada {@code tables}, por lo que se declara con el
 * identificador citado (`` `tables` `` en la anotación → {@code "tables"} en el SQL)
 * y la clase Java se llama {@code DiningTable} (nunca {@code Table}).
 * <p>
 * Trazabilidad: RF-11, RF-12, CH-M03-01, CH-M03-02, {@code MODULO3_BACKEND_SPEC.md §2.4}.
 */
@Entity
@Table(
    name = "`tables`",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_tables_number_identifier", columnNames = "number_identifier")
    },
    indexes = @Index(name = "idx_tables_sector_id", columnList = "sector_id")
)
public class DiningTable extends Auditable {

    /** Identificador único autoincremental de la mesa (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Sector al que pertenece la mesa (FK {@code fk_tables_sector_id} → {@code sectors.id}). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "sector_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_tables_sector_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Sector sector;

    /** Número o código identificador visible de la mesa (VARCHAR 30, NOT NULL, UNIQUE, ej. {@code M-01}). */
    @Column(name = "number_identifier", nullable = false, unique = true, length = 30)
    private String numberIdentifier;

    /** Capacidad máxima recomendada de comensales (INTEGER, NOT NULL, default 4). */
    @Column(name = "capacity", nullable = false)
    private Integer capacity = 4;

    /**
     * Estado operativo actual de la mesa (ENUM {@code TableStatus}, VARCHAR 20, NOT NULL).
     * Default {@code AVAILABLE} (campo inicial; la anotación {@code @DefaultValue} no existe
     * en {@code jakarta.persistence.Column}, por lo que el valor por defecto vive en el campo).
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private TableStatus status = TableStatus.AVAILABLE;

    /** Estado de habilitación físico de la mesa (BOOLEAN, NOT NULL, default TRUE). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public DiningTable() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Sector getSector() {
        return sector;
    }

    public void setSector(Sector sector) {
        this.sector = sector;
    }

    public String getNumberIdentifier() {
        return numberIdentifier;
    }

    public void setNumberIdentifier(String numberIdentifier) {
        this.numberIdentifier = numberIdentifier;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public TableStatus getStatus() {
        return status;
    }

    public void setStatus(TableStatus status) {
        this.status = status;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
