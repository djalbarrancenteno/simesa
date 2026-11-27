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
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Entidad JPA de la tabla {@code purchase_invoices} (Diccionario de Datos §4.3).
 * Extiende {@link Auditable} para created_at, updated_at y sync_status (UTC, RNF-01 / RNF-09).
 * created_at y updated_at se heredan de Auditable y se mapean a las columnas
 * created_at / updated_at de la tabla.
 * FKs:
 *   supplier_id → suppliers(id), ON DELETE RESTRICT / ON UPDATE CASCADE
 *   user_id     → users(id),     ON DELETE RESTRICT / ON UPDATE CASCADE
 */
@Entity
@Table(name = "purchase_invoices")
public class PurchaseInvoice extends Auditable {

    /** Identificador único autoincremental de la factura de compra (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Proveedor emisor (FK supplier_id → suppliers.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§4.3 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "supplier_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_purchase_invoices_supplier_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Supplier supplier;

    /** Número de factura fiscal del proveedor (VARCHAR 50, NOT NULL). */
    @Column(name = "invoice_number", nullable = false, length = 50)
    private String invoiceNumber;

    /** Fecha de emisión de la factura de compra (DATE, NOT NULL). */
    @Column(name = "emission_date", nullable = false)
    private LocalDate emissionDate;

    /** Monto total de la factura de compra (DECIMAL 12,2, NOT NULL). */
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    /** Usuario administrador que registró la compra (FK user_id → users.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§4.3 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_purchase_invoices_user_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User user;

    public PurchaseInvoice() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public void setSupplier(Supplier supplier) {
        this.supplier = supplier;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public LocalDate getEmissionDate() {
        return emissionDate;
    }

    public void setEmissionDate(LocalDate emissionDate) {
        this.emissionDate = emissionDate;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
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
