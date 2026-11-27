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
 * Entidad JPA de la tabla {@code item_modifiers} (Diccionario de Datos §5.5).
 * Registra los extras o sustituciones aplicados sobre un ítem de comanda con su costo adicional.
 * <p>
 * Trazabilidad: RF-16, CH-M03-06, {@code MODULO3_BACKEND_SPEC.md §2.7}.
 */
@Entity
@Table(name = "item_modifiers")
public class ItemModifier extends Auditable {

    /** Identificador único autoincremental del modificador (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Ítem de comanda al que se aplica el modificador (FK {@code fk_item_modifiers_order_item_id} → {@code order_items.id}, CASCADE). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "order_item_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_item_modifiers_order_item_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private OrderItem orderItem;

    /** Nombre del modificador o extra (VARCHAR 100, NOT NULL). */
    @Column(name = "modifier_name", nullable = false, length = 100)
    private String modifierName;

    /** Costo adicional sumado al precio unitario del ítem (DECIMAL 12,2, NOT NULL, default 0.00). */
    @Column(name = "additional_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal additionalCost = BigDecimal.ZERO;

    public ItemModifier() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public OrderItem getOrderItem() {
        return orderItem;
    }

    public void setOrderItem(OrderItem orderItem) {
        this.orderItem = orderItem;
    }

    public String getModifierName() {
        return modifierName;
    }

    public void setModifierName(String modifierName) {
        this.modifierName = modifierName;
    }

    public BigDecimal getAdditionalCost() {
        return additionalCost;
    }

    public void setAdditionalCost(BigDecimal additionalCost) {
        this.additionalCost = additionalCost;
    }
}
