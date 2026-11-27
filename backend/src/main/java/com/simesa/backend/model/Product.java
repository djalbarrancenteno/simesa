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
 * Entidad JPA de la tabla {@code products} (Diccionario de Datos §3.2).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * FK: category_id → categories(id), eliminación en cascada y actualización en cascada.
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(name = "products")
public class Product extends Auditable {

    /** Identificador único autoincremental del producto (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Categoría asociada (FK category_id → categories.id, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§3.2 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "category_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_products_category_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Category category;

    /** Nombre comercial del producto (VARCHAR 150, NOT NULL). */
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    /** Descripción de ingredientes o detalles del plato (TEXT, NULL). */
    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** Precio base de venta (DECIMAL 12,2, NOT NULL). */
    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice;

    /** Indica si el producto es compuesto con receta (BOOLEAN, NOT NULL, DEFAULT FALSE). */
    @Column(name = "is_composite", nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    private Boolean isComposite = false;

    /** Existencia actual en inventario directo (DECIMAL 12,2, NOT NULL, DEFAULT 0.00). */
    @Column(name = "stock_current", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal stockCurrent = BigDecimal.ZERO;

    /** Área de despacho KDS asignada (VARCHAR 30, NOT NULL, DEFAULT 'Cocina'). */
    @Column(name = "destination_area", nullable = false, length = 30, columnDefinition = "VARCHAR(30) DEFAULT 'Cocina'")
    private String destinationArea = "Cocina";

    /** Estado de oferta activa en el menú (BOOLEAN, NOT NULL, DEFAULT TRUE). */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    public Product() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public void setBasePrice(BigDecimal basePrice) {
        this.basePrice = basePrice;
    }

    public Boolean getIsComposite() {
        return isComposite;
    }

    public void setIsComposite(Boolean isComposite) {
        this.isComposite = isComposite;
    }

    public BigDecimal getStockCurrent() {
        return stockCurrent;
    }

    public void setStockCurrent(BigDecimal stockCurrent) {
        this.stockCurrent = stockCurrent;
    }

    public String getDestinationArea() {
        return destinationArea;
    }

    public void setDestinationArea(String destinationArea) {
        this.destinationArea = destinationArea;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
