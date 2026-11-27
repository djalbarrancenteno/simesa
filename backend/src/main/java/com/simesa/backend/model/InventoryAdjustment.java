package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Entidad JPA de la tabla {@code inventory_adjustments} (Diccionario de Datos §4.5).
 * Extiende {@link Auditable} para created_at, updated_at y sync_status (UTC, RNF-01 / RNF-09).
 * created_at y updated_at se heredan de Auditable.
 * FKs:
 *   supply_id → supplies(id), ON DELETE RESTRICT / ON UPDATE CASCADE
 *   user_id   → users(id),    ON DELETE RESTRICT / ON UPDATE CASCADE
 */
@Entity
@Table(name = "inventory_adjustments")
public class InventoryAdjustment extends Auditable {

    /** Identificador único autoincremental del ajuste (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Insumo ajustado (FK supply_id → supplies.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§4.5 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "supply_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_inventory_adjustments_supply_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Supply supply;

    /** Administrador responsable del ajuste (FK user_id → users.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§4.5 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_inventory_adjustments_user_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User user;

    /** Tipo de ajuste: 'positive' o 'negative' (VARCHAR 20, NOT NULL). */
    @Column(name = "adjustment_type", nullable = false, length = 20)
    private String adjustmentType;

    /** Cantidad ajustada en unidades base (DECIMAL 12,4, NOT NULL). */
    @Column(name = "quantity", nullable = false, precision = 12, scale = 4)
    private BigDecimal quantity;

    /** Motivo del ajuste (VARCHAR 100, NOT NULL). */
    @Column(name = "reason", nullable = false, length = 100)
    private String reason;

    public InventoryAdjustment() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Supply getSupply() {
        return supply;
    }

    public void setSupply(Supply supply) {
        this.supply = supply;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getAdjustmentType() {
        return adjustmentType;
    }

    public void setAdjustmentType(String adjustmentType) {
        this.adjustmentType = adjustmentType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    /** created_at heredado de Auditable. */
    public OffsetDateTime getCreatedAt() {
        return super.getCreatedAt();
    }

    /** updated_at heredado de Auditable. */
    public OffsetDateTime getUpdatedAt() {
        return super.getUpdatedAt();
    }
}
