package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Entidad JPA de la tabla {@code suppliers} (Diccionario de Datos §4.2).
 * Extiende {@link Auditable} para created_at, updated_at y sync_status (UTC, RNF-01 / RNF-09).
 * Los campos created_at y updated_at NO se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(
    name = "suppliers",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_suppliers_tax_id", columnNames = "tax_id")
    }
)
public class Supplier extends Auditable {

    /** Identificador único autoincremental del proveedor (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Número de identificación fiscal (RIF / Cédula / NIT) (VARCHAR 30, NOT NULL, UNIQUE). */
    @Column(name = "tax_id", nullable = false, length = 30, unique = true)
    private String taxId;

    /** Razón social o nombre comercial del proveedor (VARCHAR 150, NOT NULL). */
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    /** Número telefónico de contacto (VARCHAR 50, NULL). */
    @Column(name = "phone", length = 50)
    private String phone;

    /** Correo electrónico corporativo (VARCHAR 100, NULL). */
    @Column(name = "email", length = 100)
    private String email;

    /** Dirección física de ubicación (TEXT, NULL). */
    @Column(name = "address", columnDefinition = "TEXT")
    private String address;

    /** Estado comercial con el proveedor (BOOLEAN, NOT NULL, DEFAULT TRUE). */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    public Supplier() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getTaxId() {
        return taxId;
    }

    public void setTaxId(String taxId) {
        this.taxId = taxId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
