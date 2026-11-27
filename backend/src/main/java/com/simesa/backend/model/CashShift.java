package com.simesa.backend.model;

import com.simesa.backend.model.enums.CashShiftStatus;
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
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Entidad JPA de la tabla {@code cash_shifts} (Diccionario de Datos §6.1).
 * <p>
 * Turnos de caja de los cajeros con fondo inicial en moneda local y divisas,
 * arqueo y cierre formal. RN-08 (un solo turno abierto por cajero) se garantiza
 * en la capa de servicio con bloqueo pesimista sobre la fila de {@code users}
 * ({@code MODULO5_BACKEND_SPEC.md §2.2}), porque H2 no soporta índices únicos
 * parciales.
 * <p>
 * Trazabilidad: RF-34, RN-08, CH-M05-01, {@code MODULO5_BACKEND_SPEC.md §2.2}.
 */
@Entity
@Table(
    name = "cash_shifts",
    indexes = {
        @Index(name = "idx_cash_shifts_user_id", columnList = "user_id"),
        @Index(name = "idx_cash_shifts_status", columnList = "status")
    }
)
public class CashShift extends Auditable {

    /** Identificador único autoincremental del turno de caja (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Cajero responsable del turno (FK {@code fk_cash_shifts_user_id} → {@code users.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_cash_shifts_user_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User user;

    /** Fecha y hora UTC de apertura del turno, sellada por el servidor (NOT NULL). */
    @Column(name = "opened_at", nullable = false)
    private OffsetDateTime openedAt;

    /** Fecha y hora UTC de cierre y arqueo del turno (NULL mientras está abierto). */
    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    /** Fondo inicial de caja en moneda local / Bolívares (DECIMAL 12,2, NOT NULL, DEFAULT 0.00, {@code >= 0}). */
    @Column(name = "initial_cash_lcu", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal initialCashLcu = BigDecimal.ZERO;

    /** Fondo inicial de caja en divisas (DECIMAL 12,2, NOT NULL, DEFAULT 0.00, {@code >= 0}). */
    @Column(name = "initial_cash_fc", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal initialCashFc = BigDecimal.ZERO;

    /** Efectivo contado en moneda local durante el arqueo (DECIMAL 12,2, NULL).
     * Un solo campo: el conteo es en Bs ({@code MODULO5_BACKEND_SPEC.md §11.14});
     * el esperado en divisas se devuelve solo como referencia informativa del acta.
     */
    @Column(name = "final_counted_cash", precision = 12, scale = 2)
    private BigDecimal finalCountedCash;

    /** Estado del turno (ENUM {@code CashShiftStatus}, VARCHAR 30, NOT NULL, default OPEN). */
    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private CashShiftStatus status = CashShiftStatus.OPEN;

    public CashShift() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public OffsetDateTime getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(OffsetDateTime openedAt) {
        this.openedAt = openedAt;
    }

    public OffsetDateTime getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(OffsetDateTime closedAt) {
        this.closedAt = closedAt;
    }

    public BigDecimal getInitialCashLcu() {
        return initialCashLcu;
    }

    public void setInitialCashLcu(BigDecimal initialCashLcu) {
        this.initialCashLcu = initialCashLcu;
    }

    public BigDecimal getInitialCashFc() {
        return initialCashFc;
    }

    public void setInitialCashFc(BigDecimal initialCashFc) {
        this.initialCashFc = initialCashFc;
    }

    public BigDecimal getFinalCountedCash() {
        return finalCountedCash;
    }

    public void setFinalCountedCash(BigDecimal finalCountedCash) {
        this.finalCountedCash = finalCountedCash;
    }

    public CashShiftStatus getStatus() {
        return status;
    }

    public void setStatus(CashShiftStatus status) {
        this.status = status;
    }
}
