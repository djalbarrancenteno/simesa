package com.simesa.backend.model;

import com.simesa.backend.model.enums.ReservationStatus;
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

import java.time.OffsetDateTime;

/**
 * Entidad JPA de la tabla {@code reservations} (Diccionario de Datos §8.1, Módulo 7).
 * <p>
 * Reserva formal de una mesa a futuro: el ciclo completo (crear, editar, cancelar,
 * convertir en comanda) está especificado en {@code MODULO7_BACKEND_SPEC.md §§3-4}.
 * Sin restricción {@code UNIQUE}: se admiten varias reservas {@code ACTIVE} por la
 * misma mesa a horas distintas (RN-R3).
 * <p>
 * Trazabilidad: M3 §11.11 (reservas diferidas a fase posterior, sin RF nuevos),
 * {@code MODULO7_BACKEND_SPEC.md §2.1}. Módulo 100 % online: {@code sync_status}
 * siempre {@code SYNCED} (doctrina M4 §2.5).
 */
@Entity
@Table(
    name = "reservations",
    indexes = {
        @Index(name = "idx_reservations_table_id", columnList = "table_id"),
        @Index(name = "idx_reservations_reservation_time", columnList = "reservation_time"),
        @Index(name = "idx_reservations_status", columnList = "status")
    }
)
public class Reservation extends Auditable {

    /** Identificador único autoincremental de la reserva (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Mesa reservada (FK {@code fk_reservations_table_id} → {@code "tables".id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "table_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_reservations_table_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private DiningTable table;

    /** Nombre del cliente que reserva (VARCHAR 150, NOT NULL). */
    @Column(name = "client_name", nullable = false, length = 150)
    private String clientName;

    /** Teléfono de contacto del cliente (VARCHAR 30, NULL). */
    @Column(name = "client_phone", length = 30)
    private String clientPhone;

    /** Fecha y hora de la reserva en UTC (TIMESTAMP WITH TIME ZONE, NOT NULL). */
    @Column(name = "reservation_time", nullable = false)
    private OffsetDateTime reservationTime;

    /**
     * Estado de la reserva (ENUM {@code ReservationStatus}, VARCHAR 20, NOT NULL).
     * Default {@code ACTIVE}; {@code FULFILLED} solo se alcanza por conversión a
     * comanda y {@code CANCELLED} por cancelación explícita o auto-liberación (RN-R4).
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private ReservationStatus status = ReservationStatus.ACTIVE;

    public Reservation() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public DiningTable getTable() {
        return table;
    }

    public void setTable(DiningTable table) {
        this.table = table;
    }

    public String getClientName() {
        return clientName;
    }

    public void setClientName(String clientName) {
        this.clientName = clientName;
    }

    public String getClientPhone() {
        return clientPhone;
    }

    public void setClientPhone(String clientPhone) {
        this.clientPhone = clientPhone;
    }

    public OffsetDateTime getReservationTime() {
        return reservationTime;
    }

    public void setReservationTime(OffsetDateTime reservationTime) {
        this.reservationTime = reservationTime;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }
}
