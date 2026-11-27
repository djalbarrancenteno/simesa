package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;

/**
 * Entidad JPA de la tabla {@code invoice_details} (Diccionario de Datos §6.3).
 * <p>
 * Snapshot de las líneas facturadas al momento del cobro: una fila por ítem
 * no anulado de la comanda, nunca recalculada (doctrina M3 §4.5.4). El precio
 * unitario es el precio efectivo (incluye el costo de modificadores,
 * {@code MODULO5_BACKEND_SPEC.md §11.10}) y la garantía
 * Σ {@code invoice_details.subtotal} = {@code invoices.subtotal} es del
 * servicio de cobro.
 * <p>
 * Trazabilidad: RF-24, RN-01, CH-M05-05, {@code MODULO5_BACKEND_SPEC.md §2.4}.
 */
@Entity
@Table(
    name = "invoice_details",
    indexes = {
        @Index(name = "idx_invoice_details_invoice_id", columnList = "invoice_id")
    }
)
public class InvoiceDetail extends Auditable {

    /** Identificador único autoincremental de la línea de factura (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Factura asociada (FK {@code fk_invoice_details_invoice_id} → {@code invoices.id}, NOT NULL, CASCADE). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "invoice_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_invoice_details_invoice_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Invoice invoice;

    /** Snapshot del nombre vigente del producto al cobrar (VARCHAR 150, NOT NULL). */
    @Column(name = "product_name", nullable = false, length = 150)
    private String productName;

    /** Cantidad facturada (INTEGER, NOT NULL, {@code >= 1}). */
    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    /** Precio unitario efectivo, incluye modificadores (DECIMAL 12,2, NOT NULL, §11.10). */
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    /** Subtotal de la línea (DECIMAL 12,2, NOT NULL; {@code = quantity × unitPrice}). */
    @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    public InvoiceDetail() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public void setInvoice(Invoice invoice) {
        this.invoice = invoice;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }
}
