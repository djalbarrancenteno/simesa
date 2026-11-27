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

/**
 * Entidad JPA de la tabla {@code purchase_details} (Diccionario de Datos §4.4).
 * Extiende {@link Auditable} para created_at, updated_at y sync_status (UTC, RNF-01 / RNF-09).
 * FKs:
 *   invoice_id → purchase_invoices(id), ON DELETE CASCADE  / ON UPDATE CASCADE
 *   supply_id  → supplies(id),         ON DELETE RESTRICT / ON UPDATE CASCADE
 * Los campos created_at y updated_at NO se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(name = "purchase_details")
public class PurchaseDetail extends Auditable {

    /** Identificador único de la línea de detalle (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Factura de compra asociada (FK invoice_id → purchase_invoices.id, NOT NULL).
     * ON DELETE CASCADE / ON UPDATE CASCADE (§4.4 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "invoice_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_purchase_details_invoice_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PurchaseInvoice invoice;

    /** Insumo adquirido (FK supply_id → supplies.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§4.4 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "supply_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_purchase_details_supply_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Supply supply;

    /** Cantidad adquirida en unidades de compra (DECIMAL 12,4, NOT NULL). */
    @Column(name = "quantity_purchased", nullable = false, precision = 12, scale = 4)
    private BigDecimal quantityPurchased;

    /** Costo unitario de adquisición por unidad de compra (DECIMAL 12,4, NOT NULL). */
    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 4)
    private BigDecimal unitCost;

    public PurchaseDetail() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public PurchaseInvoice getInvoice() {
        return invoice;
    }

    public void setInvoice(PurchaseInvoice invoice) {
        this.invoice = invoice;
    }

    public Supply getSupply() {
        return supply;
    }

    public void setSupply(Supply supply) {
        this.supply = supply;
    }

    public BigDecimal getQuantityPurchased() {
        return quantityPurchased;
    }

    public void setQuantityPurchased(BigDecimal quantityPurchased) {
        this.quantityPurchased = quantityPurchased;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void setUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }
}
