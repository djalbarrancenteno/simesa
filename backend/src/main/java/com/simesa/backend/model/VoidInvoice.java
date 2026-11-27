package com.simesa.backend.model;

import com.simesa.backend.model.enums.InventoryAction;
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
 * Entidad JPA de la tabla {@code void_invoices} (Diccionario de Datos §6.5).
 * <p>
 * Anulación formal de una factura, autorizada por el Administrador, con motivo
 * y acción de inventario (RF-35). Una sola fila por factura (idempotencia 409
 * en el servicio). La nota emite su correlativo propio {@code ANU-%06d} — serie
 * propia, única, consecutiva y sin saltos, asignada por el servidor con
 * bloqueo pesimista + {@code UNIQUE} de respaldo (decisión ratificada por el
 * usuario, 27-11-2026, {@code MODULO5_BACKEND_SPEC.md §11.16/§12.3}).
 * <p>
 * Trazabilidad: RF-35, RN-03, RN-07, CH-M05-06, {@code MODULO5_BACKEND_SPEC.md §2.6}.
 */
@Entity
@Table(
    name = "void_invoices",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_void_invoices_sequential_number", columnNames = "sequential_number")
    },
    indexes = {
        @Index(name = "idx_void_invoices_invoice_id", columnList = "invoice_id"),
        @Index(name = "idx_void_invoices_user_id", columnList = "user_id")
    }
)
public class VoidInvoice extends Auditable {

    /** Identificador único autoincremental del registro de anulación (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Factura anulada (FK {@code fk_void_invoices_invoice_id} → {@code invoices.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "invoice_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_void_invoices_invoice_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Invoice invoice;

    /** Administrador autorizador de la anulación (FK {@code fk_void_invoices_user_id} → {@code users.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_void_invoices_user_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User user;

    /** Motivo obligatorio de la anulación en español (TEXT, NOT NULL). */
    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    /** Acción ejecutada sobre el stock (ENUM {@code InventoryAction}, VARCHAR 30, NOT NULL). */
    @Enumerated(EnumType.STRING)
    @Column(name = "inventory_action", nullable = false, length = 30)
    private InventoryAction inventoryAction;

    /** Número correlativo de la nota de anulación, formato {@code ANU-%06d} (VARCHAR 50, NOT NULL, UNIQUE, RN-03).
     * Serie propia independiente de {@code FAC-}, asignada por el servidor; nunca
     * proviene del cliente. Decisión ratificada por el usuario, 27-11-2026:
     * {@code MODULO5_BACKEND_SPEC.md §11.16/§12.3}.
     */
    @Column(name = "sequential_number", nullable = false, unique = true, length = 50)
    private String sequentialNumber;

    public VoidInvoice() {}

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

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public InventoryAction getInventoryAction() {
        return inventoryAction;
    }

    public void setInventoryAction(InventoryAction inventoryAction) {
        this.inventoryAction = inventoryAction;
    }

    public String getSequentialNumber() {
        return sequentialNumber;
    }

    public void setSequentialNumber(String sequentialNumber) {
        this.sequentialNumber = sequentialNumber;
    }
}
