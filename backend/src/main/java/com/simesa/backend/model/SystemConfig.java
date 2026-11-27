package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * Entidad JPA de la tabla {@code system_config} (Diccionario de Datos §6.6).
 * <p>
 * Fila única de parámetros globales ({@code id = 1}, creada por el seeder de
 * forma idempotente): identidad del establecimiento, tasa de cambio y
 * alícuotas que la caja consume en cada cobro. Sin {@code is_active} ni soft
 * delete ({@code MODULO5_BACKEND_SPEC.md §2.1 regla 6}): no hay filas
 * adicionales que habilitar o deshabilitar.
 * <p>
 * Trazabilidad: RF-22, RF-30, RF-31, CH-M05-03, {@code MODULO5_BACKEND_SPEC.md §2.7}.
 */
@Entity
@Table(name = "system_config")
public class SystemConfig extends Auditable {

    /** Identificador único de la configuración (PK; fila única {@code id = 1}, creada por el seeder §8.1). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Razón social del establecimiento (VARCHAR 150, NOT NULL). */
    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    /** RIF o identificación fiscal del establecimiento (VARCHAR 30, NOT NULL). */
    @Column(name = "company_tax_id", nullable = false, length = 30)
    private String companyTaxId;

    /** Dirección fiscal completa (TEXT, NOT NULL). */
    @Column(name = "address", nullable = false, columnDefinition = "TEXT")
    private String address;

    /** Teléfono corporativo (VARCHAR 50, NOT NULL). */
    @Column(name = "phone", nullable = false, length = 50)
    private String phone;

    /** Ruta de almacenamiento del logotipo institucional (VARCHAR 255, NULL). */
    @Column(name = "logo_path", length = 255)
    private String logoPath;

    /** Tasa de cambio oficial vigente, moneda base por divisa (DECIMAL 12,4, NOT NULL, {@code > 0}). */
    @Column(name = "exchange_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal exchangeRate;

    /** Porcentaje de alícuota general de IVA (DECIMAL 5,2, NOT NULL, DEFAULT 16.00, {@code >= 0}). */
    @Column(name = "iva_percentage", nullable = false, precision = 5, scale = 2, columnDefinition = "DECIMAL(5,2) DEFAULT 16.00")
    private BigDecimal ivaPercentage = new BigDecimal("16.00");

    /** Porcentaje de alícuota de IGTF sobre divisas (DECIMAL 5,2, NOT NULL, DEFAULT 3.00, {@code >= 0}). */
    @Column(name = "igtf_percentage", nullable = false, precision = 5, scale = 2, columnDefinition = "DECIMAL(5,2) DEFAULT 3.00")
    private BigDecimal igtfPercentage = new BigDecimal("3.00");

    public SystemConfig() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getCompanyTaxId() {
        return companyTaxId;
    }

    public void setCompanyTaxId(String companyTaxId) {
        this.companyTaxId = companyTaxId;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getLogoPath() {
        return logoPath;
    }

    public void setLogoPath(String logoPath) {
        this.logoPath = logoPath;
    }

    public BigDecimal getExchangeRate() {
        return exchangeRate;
    }

    public void setExchangeRate(BigDecimal exchangeRate) {
        this.exchangeRate = exchangeRate;
    }

    public BigDecimal getIvaPercentage() {
        return ivaPercentage;
    }

    public void setIvaPercentage(BigDecimal ivaPercentage) {
        this.ivaPercentage = ivaPercentage;
    }

    public BigDecimal getIgtfPercentage() {
        return igtfPercentage;
    }

    public void setIgtfPercentage(BigDecimal igtfPercentage) {
        this.igtfPercentage = igtfPercentage;
    }
}
