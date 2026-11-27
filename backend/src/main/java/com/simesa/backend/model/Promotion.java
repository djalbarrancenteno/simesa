package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Entidad JPA de la tabla {@code promotions} (Diccionario de Datos §3.4).
 * Extiende {@link Auditable} para created_at, updated_at y sync_status (UTC, RNF-01 / RNF-09).
 * {@code target_id} NO es una clave foránea según el diccionario (solo NOT NULL).
 * Los campos created_at y updated_at NO se redeclaran; se heredan de Auditable.
 */
@Entity
@Table(name = "promotions")
public class Promotion extends Auditable {

    /** Identificador único autoincremental de la promoción (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre descriptivo de la promoción (VARCHAR 100, NOT NULL). */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** Nivel de aplicación: 'product' o 'category' (VARCHAR 30, NOT NULL). */
    @Column(name = "target_type", nullable = false, length = 30)
    private String targetType;

    /** ID del producto o categoría al que aplica (INTEGER, NOT NULL, sin FK). */
    @Column(name = "target_id", nullable = false)
    private Integer targetId;

    /** Tipo de descuento: 'percentage' o 'fixed_amount' (VARCHAR 20, NOT NULL). */
    @Column(name = "discount_type", nullable = false, length = 20)
    private String discountType;

    /** Valor numérico del descuento (DECIMAL 12,2, NOT NULL). */
    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountValue;

    /** Fecha de inicio de vigencia (DATE, NOT NULL). */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Fecha de culminación de vigencia (DATE, NOT NULL). */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** Días de la semana permitidos (VARCHAR 20, NOT NULL, ej. '1,2,3,4,5'). */
    @Column(name = "days_of_week", nullable = false, length = 20)
    private String daysOfWeek;

    /** Hora de inicio diaria de validez (TIME, NOT NULL). */
    @Column(name = "time_start", nullable = false)
    private LocalTime timeStart;

    /** Hora de culminación diaria de validez (TIME, NOT NULL). */
    @Column(name = "time_end", nullable = false)
    private LocalTime timeEnd;

    /** Estado de activación general (BOOLEAN, NOT NULL, DEFAULT TRUE). */
    @Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    private Boolean isActive = true;

    public Promotion() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public Integer getTargetId() {
        return targetId;
    }

    public void setTargetId(Integer targetId) {
        this.targetId = targetId;
    }

    public String getDiscountType() {
        return discountType;
    }

    public void setDiscountType(String discountType) {
        this.discountType = discountType;
    }

    public BigDecimal getDiscountValue() {
        return discountValue;
    }

    public void setDiscountValue(BigDecimal discountValue) {
        this.discountValue = discountValue;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(String daysOfWeek) {
        this.daysOfWeek = daysOfWeek;
    }

    public LocalTime getTimeStart() {
        return timeStart;
    }

    public void setTimeStart(LocalTime timeStart) {
        this.timeStart = timeStart;
    }

    public LocalTime getTimeEnd() {
        return timeEnd;
    }

    public void setTimeEnd(LocalTime timeEnd) {
        this.timeEnd = timeEnd;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
