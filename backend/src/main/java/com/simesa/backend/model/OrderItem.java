package com.simesa.backend.model;

import com.simesa.backend.model.enums.ItemStatus;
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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Entidad JPA de la tabla {@code order_items} (Diccionario de Datos §5.4).
 * <p>
 * Trazabilidad: RF-16, RF-17, RN-05, RN-06, CH-M03-06, CH-M03-07, {@code MODULO3_BACKEND_SPEC.md §2.6}.
 * <p>
 * Decision ratificada en {@code MODULO3_BACKEND_SPEC.md §11.6}: se añaden las columnas de
 * anulación/merma ({@code cancelled_by_user_id}, {@code authorized_by_user_id},
 * {@code cancellation_reason}, {@code cancelled_at}, {@code is_waste}, {@code waste_quantity})
 * que no figuran en el diccionario original pero son exigidas por RF-17.
 */
@Entity
@Table(
    name = "order_items",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_order_items_order_client_uuid", columnNames = {"order_id", "client_uuid"})
    },
    indexes = {
        @Index(name = "idx_order_items_order_id", columnList = "order_id"),
        @Index(name = "idx_order_items_status", columnList = "status")
    }
)
public class OrderItem extends Auditable {

    /** Identificador único autoincremental del ítem de comanda (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Identificador offline del ítem (UUID, NOT NULL, parte de la clave única compuesta). */
    @Column(name = "client_uuid", nullable = false)
    private UUID clientUuid;

    /** Comanda a la que pertenece el ítem (FK {@code fk_order_items_order_id} → {@code orders.id}, CASCADE). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "order_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_order_items_order_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CustomerOrder order;

    /** Producto solicitado (FK {@code fk_order_items_product_id} → {@code products.id}, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "product_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_order_items_product_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Product product;

    /** Cantidad solicitada del producto (INTEGER, NOT NULL, default 1). */
    @Column(name = "quantity", nullable = false)
    private Integer quantity = 1;

    /** Precio unitario snapshot (DECIMAL 12,2, NOT NULL). */
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    /** Estado de despacho KDS (ENUM {@code ItemStatus}, VARCHAR 20, NOT NULL, default PENDING). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private ItemStatus status = ItemStatus.PENDING;

    /** Área de preparación asignada (VARCHAR 30, NOT NULL, default {@code Cocina}). */
    @Column(name = "destination_area", nullable = false, length = 30)
    private String destinationArea = "Cocina";

    /** Observaciones de preparación (VARCHAR 255, NULL). */
    @Column(name = "notes", length = 255)
    private String notes;

    /** Usuario que ejecutó la anulación/disminución (FK {@code fk_order_items_cancelled_by}, NULL). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "cancelled_by_user_id",
        foreignKey = @ForeignKey(name = "fk_order_items_cancelled_by")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User cancelledByUser;

    /** Administrador que autorizó la anulación/disminución (FK {@code fk_order_items_authorized_by}, NULL). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "authorized_by_user_id",
        foreignKey = @ForeignKey(name = "fk_order_items_authorized_by")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User authorizedByUser;

    /** Motivo de la anulación/disminución (VARCHAR 255, NULL). */
    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    /** Marca de tiempo UTC de la última anulación/disminución (TIMESTAMP WITH TIME ZONE, NULL). */
    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    /** Indica si la anulación/disminución se registró como merma (BOOLEAN, NOT NULL, default FALSE). */
    @Column(name = "is_waste", nullable = false)
    private Boolean isWaste = false;

    /** Cantidad acumulada anulada como merma (DECIMAL 12,2, NOT NULL, default 0.00). */
    @Column(name = "waste_quantity", nullable = false, precision = 12, scale = 2)
    private BigDecimal wasteQuantity = BigDecimal.ZERO;

    public OrderItem() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public UUID getClientUuid() {
        return clientUuid;
    }

    public void setClientUuid(UUID clientUuid) {
        this.clientUuid = clientUuid;
    }

    public CustomerOrder getOrder() {
        return order;
    }

    public void setOrder(CustomerOrder order) {
        this.order = order;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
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

    public ItemStatus getStatus() {
        return status;
    }

    public void setStatus(ItemStatus status) {
        this.status = status;
    }

    public String getDestinationArea() {
        return destinationArea;
    }

    public void setDestinationArea(String destinationArea) {
        this.destinationArea = destinationArea;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public User getCancelledByUser() {
        return cancelledByUser;
    }

    public void setCancelledByUser(User cancelledByUser) {
        this.cancelledByUser = cancelledByUser;
    }

    public User getAuthorizedByUser() {
        return authorizedByUser;
    }

    public void setAuthorizedByUser(User authorizedByUser) {
        this.authorizedByUser = authorizedByUser;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public OffsetDateTime getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(OffsetDateTime cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public Boolean getIsWaste() {
        return isWaste;
    }

    public void setIsWaste(Boolean isWaste) {
        this.isWaste = isWaste;
    }

    public BigDecimal getWasteQuantity() {
        return wasteQuantity;
    }

    public void setWasteQuantity(BigDecimal wasteQuantity) {
        this.wasteQuantity = wasteQuantity;
    }
}
