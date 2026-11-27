package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;

/**
 * Entidad JPA de la tabla {@code supplies} (Diccionario de Datos §4.1).
 * Extiende {@link Auditable} para los campos created_at, updated_at y sync_status con control UTC (RNF-01 / RNF-09).
 * Los campos created_at y updated_at no se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(
    name = "supplies",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_supplies_code", columnNames = "code")
    }
)
public class Supply extends Auditable {

    /** Identificador único autoincremental del insumo (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Código SKU o referencia interna del insumo (VARCHAR 50, NOT NULL, UNIQUE). */
    @Column(name = "code", nullable = false, length = 50, unique = true)
    private String code;

    /** Nombre descriptivo del insumo (VARCHAR 150, NOT NULL). */
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    /** Unidad base de consumo interno y deducción en receta (VARCHAR 20, NOT NULL). */
    @Column(name = "unit_base", nullable = false, length = 20)
    private String unitBase;

    /** Unidad de adquisición comercial en compras (VARCHAR 20, NOT NULL). */
    @Column(name = "unit_purchase", nullable = false, length = 20)
    private String unitPurchase;

    /** Factor multiplicador 1 unidad de compra → unidades base (DECIMAL 12,4, NOT NULL, DEFAULT 1.0000). */
    @Column(name = "conversion_factor", nullable = false, precision = 12, scale = 4, columnDefinition = "DECIMAL(12,4) DEFAULT 1.0000")
    private BigDecimal conversionFactor = BigDecimal.ONE;

    /** Costo promedio ponderado actual por unidad base (DECIMAL 12,4, NOT NULL, DEFAULT 0.0000). */
    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 4, columnDefinition = "DECIMAL(12,4) DEFAULT 0.0000")
    private BigDecimal unitCost = BigDecimal.ZERO;

    /** Existencia actual acumulada en unidades base (DECIMAL 12,4, NOT NULL, DEFAULT 0.0000). */
    @Column(name = "stock_current", nullable = false, precision = 12, scale = 4, columnDefinition = "DECIMAL(12,4) DEFAULT 0.0000")
    private BigDecimal stockCurrent = BigDecimal.ZERO;

    /** Stock mínimo de seguridad para alertas de quiebre (DECIMAL 12,4, NOT NULL, DEFAULT 0.0000). */
    @Column(name = "min_stock", nullable = false, precision = 12, scale = 4, columnDefinition = "DECIMAL(12,4) DEFAULT 0.0000")
    private BigDecimal minStock = BigDecimal.ZERO;

    /** Estado de disponibilidad del insumo (BOOLEAN, NOT NULL, DEFAULT TRUE).
     * Campo requerido por el contrato CH-M02-06 (filtro isActive y desactivación de insumo).
     */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    public Supply() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUnitBase() {
        return unitBase;
    }

    public void setUnitBase(String unitBase) {
        this.unitBase = unitBase;
    }

    public String getUnitPurchase() {
        return unitPurchase;
    }

    public void setUnitPurchase(String unitPurchase) {
        this.unitPurchase = unitPurchase;
    }

    public BigDecimal getConversionFactor() {
        return conversionFactor;
    }

    public void setConversionFactor(BigDecimal conversionFactor) {
        this.conversionFactor = conversionFactor;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void setUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }

    public BigDecimal getStockCurrent() {
        return stockCurrent;
    }

    public void setStockCurrent(BigDecimal stockCurrent) {
        this.stockCurrent = stockCurrent;
    }

    public BigDecimal getMinStock() {
        return minStock;
    }

    public void setMinStock(BigDecimal minStock) {
        this.minStock = minStock;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
