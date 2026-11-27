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
 * Entidad JPA de la tabla {@code recipes} (Diccionario de Datos §3.3).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * FKs:
 *   product_id → products(id), con eliminación en cascada y actualización en cascada
 *   supply_id  → supplies(id), con restricción al eliminar y actualización en cascada
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 * <p>
 * Nota: el diccionario define una PK simple {@code id}. La clase obsoleta
 * {@code RecetaProductoId} (clave compuesta embebida) queda en desuso.
 */
@Entity
@Table(name = "recipes")
public class Recipe extends Auditable {

    /** Identificador único autoincremental de la línea de receta (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Producto compuesto asociado (FK product_id → products.id, NOT NULL).
     * ON DELETE CASCADE / ON UPDATE CASCADE (§3.3 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "product_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_recipes_product_id")
    )
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Product product;

    /** Insumo de materia prima requerido (FK supply_id → supplies.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§3.3 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "supply_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_recipes_supply_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Supply supply;

    /** Cantidad requerida del insumo en unidad base (DECIMAL 12,4, NOT NULL). */
    @Column(name = "quantity", nullable = false, precision = 12, scale = 4)
    private BigDecimal quantity;

    public Recipe() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public Supply getSupply() {
        return supply;
    }

    public void setSupply(Supply supply) {
        this.supply = supply;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }
}