package com.simesa.backend.model;

import com.simesa.backend.model.enums.OrderStatus;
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
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Entidad JPA de la tabla {@code orders} (Diccionario de Datos §5.3).
 * <p>
 * Decision ratificada en {@code MODULO3_BACKEND_SPEC.md §2.5 / §11.16}: la clase se llama
 * {@code CustomerOrder} (nunca {@code Order}, colisión con la palabra reservada de HQL/JPQL)
 * y el nombre físico de la tabla sigue siendo {@code orders}.
 * <p>
 * Trazabilidad: RF-13, RF-21, RN-01, RN-06, CH-M03-03, CH-M03-07, {@code MODULO3_BACKEND_SPEC.md §2.5}.
 */
@Entity
@Table(
    name = "orders",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_orders_client_uuid", columnNames = "client_uuid")
    },
    indexes = {
        @Index(name = "idx_orders_table_id", columnList = "table_id"),
        @Index(name = "idx_orders_user_id", columnList = "user_id"),
        @Index(name = "idx_orders_status", columnList = "status"),
        @Index(name = "idx_orders_sent_at", columnList = "sent_at")
    }
)
public class CustomerOrder extends Auditable {

    /** Identificador único autoincremental de la comanda (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Identificador offline de la comanda (UUID, NOT NULL, UNIQUE, clave de idempotencia). */
    @Column(name = "client_uuid", nullable = false, unique = true)
    private UUID clientUuid;

    /** Mesa asociada (FK {@code fk_orders_table_id} → {@code "tables".id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "table_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_orders_table_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private DiningTable table;

    /** Mesonero creador y custodio de la comanda (FK {@code fk_orders_user_id} → {@code users.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_orders_user_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private User user;

    /** Número de comensales atendidos en la cuenta (INTEGER, NOT NULL, default 1). */
    @Column(name = "diners_count", nullable = false)
    private Integer dinersCount = 1;

    /** Nombre o razón social del cliente para facturación (VARCHAR 150, NULL). */
    @Column(name = "client_name", length = 150)
    private String clientName;

    /** Cédula o RIF del cliente para facturación (VARCHAR 30, NULL). */
    @Column(name = "client_tax_id", length = 30)
    private String clientTaxId;

    /** Estado de la comanda (ENUM {@code OrderStatus}, VARCHAR 20, NOT NULL, default OPEN). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private OrderStatus status = OrderStatus.OPEN;

    /** Sello UTC de la transmisión a despacho (TIMESTAMP WITH TIME ZONE, NULL).
     * Lo estampa el servidor al aplicar {@code OPEN→SENT} (online y offline) en la misma
     * transacción que las reservas; da el orden FIFO cronológico de la cola KDS
     * ({@code MODULO4_BACKEND_SPEC.md §4.3.1}) y se re-sella al reenviar tras una reversión
     * {@code PREBILL→OPEN} ({@code MODULO4_BACKEND_SPEC.md §11.16}).
     * Trazabilidad: RF-19 «registrando la hora de emisión», CH-M04-02,
     * {@code MODULO4_BACKEND_SPEC.md §2.4}.
     */
    @Column(name = "sent_at")
    private OffsetDateTime sentAt;

    public CustomerOrder() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public UUID getClientUuid() {
        return clientUuid;
    }

    public void setClientUuid(UUID clientUuid) {
        this.clientUuid = clientUuid;
    }

    public DiningTable getTable() {
        return table;
    }

    public void setTable(DiningTable table) {
        this.table = table;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Integer getDinersCount() {
        return dinersCount;
    }

    public void setDinersCount(Integer dinersCount) {
        this.dinersCount = dinersCount;
    }

    public String getClientName() {
        return clientName;
    }

    public void setClientName(String clientName) {
        this.clientName = clientName;
    }

    public String getClientTaxId() {
        return clientTaxId;
    }

    public void setClientTaxId(String clientTaxId) {
        this.clientTaxId = clientTaxId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public OffsetDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(OffsetDateTime sentAt) {
        this.sentAt = sentAt;
    }
}
