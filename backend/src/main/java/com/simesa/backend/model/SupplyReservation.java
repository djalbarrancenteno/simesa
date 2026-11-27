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
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;

/**
 * Entidad JPA de la tabla {@code supply_reservations} (Diccionario de Datos §5.8).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 * <p>
 * Reserva lógica de insumos por ítem transmitido, entre la transmisión a despacho y la
 * deducción definitiva del inventario (RF-19 «reservando temporalmente los insumos del
 * inventario», CH-M04-02, {@code MODULO4_BACKEND_SPEC.md §2.5 / §6}).
 * <p>
 * Semántica de vida ({@code MODULO4_BACKEND_SPEC.md §2.5 / §11.7}): «reserva activa» =
 * fila existente; liberar = borrado físico (no hay flag de estado ni soft delete), de modo
 * que el stock reservado de un insumo es la suma directa de las cantidades de sus filas.
 * Solo los productos compuestos generan filas (una por línea de receta con
 * {@code quantity > 0}); los simples se controlan sobre {@code products.stock_current}.
 * Las filas son registro operativo del servidor y nunca se sincronizan al cliente
 * ({@code MODULO4_BACKEND_SPEC.md §2.1.3}, doctrina M3 §11.8).
 */
@Entity
@Table(
    name = "supply_reservations",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_supply_reservations_item_supply", columnNames = {"order_item_id", "supply_id"})
    },
    indexes = {
        @Index(name = "idx_supply_reservations_order_item_id", columnList = "order_item_id"),
        @Index(name = "idx_supply_reservations_supply_id", columnList = "supply_id")
    }
)
public class SupplyReservation extends Auditable {

    /** Identificador único autoincremental de la reserva (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Insumo reservado (FK {@code fk_supply_reservations_supply_id} → {@code supplies.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "supply_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_supply_reservations_supply_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Supply supply;

    /** Ítem de comanda por el que se reserva (FK {@code fk_supply_reservations_order_item_id} → {@code order_items.id}, NOT NULL, CASCADE). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "order_item_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_supply_reservations_order_item_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private OrderItem orderItem;

    /** Cantidad reservada en unidad base (DECIMAL 12,4, NOT NULL).
     * Igual a {@code recipe.quantity × item.quantity} en el momento del cálculo; una fila
     * por línea de receta del ítem (restricción {@code uk_supply_reservations_item_supply}).
     */
    @Column(name = "quantity", nullable = false, precision = 12, scale = 4)
    private BigDecimal quantity;

    public SupplyReservation() {}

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

    public OrderItem getOrderItem() {
        return orderItem;
    }

    public void setOrderItem(OrderItem orderItem) {
        this.orderItem = orderItem;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }
}
