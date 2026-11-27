package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Entidad JPA de la tabla {@code invoices} (Diccionario de Datos §6.2).
 * <p>
 * Cabecera del comprobante administrativo de venta emitido por el cobro de una
 * comanda: correlativo {@code FAC-%06d} único, consecutivo y sin saltos (RN-03),
 * asignado por el servidor con bloqueo pesimista + {@code UNIQUE} de respaldo.
 * Inmutable (RN-07/RNF-06): no existe edición ni borrado; la corrección es la
 * anulación ({@code VoidInvoice}).
 * <p>
 * Trazabilidad: RF-22, RF-24, RN-02, RN-03, RN-07, RN-08, CH-M05-03/05,
 * {@code MODULO5_BACKEND_SPEC.md §2.3}.
 */
@Entity
@Table(
    name = "invoices",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_invoices_sequential_number", columnNames = "sequential_number")
    },
    indexes = {
        @Index(name = "idx_invoices_order_id", columnList = "order_id"),
        @Index(name = "idx_invoices_cash_shift_id", columnList = "cash_shift_id"),
        @Index(name = "idx_invoices_emission_date", columnList = "emission_date")
    }
)
public class Invoice extends Auditable {

    /** Identificador único autoincremental de la factura (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Comanda liquidada (FK {@code fk_invoices_order_id} → {@code orders.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "order_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_invoices_order_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private CustomerOrder order;

    /** Turno de caja abierto del usuario autenticado al cobrar (FK {@code fk_invoices_cash_shift_id} → {@code cash_shifts.id}, NOT NULL, RESTRICT; RN-08). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "cash_shift_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_invoices_cash_shift_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private CashShift cashShift;

    /** Número correlativo de la factura, formato {@code FAC-%06d} (VARCHAR 50, NOT NULL, UNIQUE, RN-03).
     * Asignado por el servidor; nunca proviene del cliente.
     */
    @Column(name = "sequential_number", nullable = false, unique = true, length = 50)
    private String sequentialNumber;

    /** Fecha y hora UTC de emisión, sellada por el servidor (NOT NULL). */
    @Column(name = "emission_date", nullable = false)
    private OffsetDateTime emissionDate;

    /** Monto subtotal antes de impuestos, en moneda local / LCU (DECIMAL 12,2, NOT NULL). */
    @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Monto del IVA aplicable, en LCU (DECIMAL 12,2, NOT NULL). */
    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal taxAmount;

    /** Monto del IGTF sobre efectivo en divisas, cobrado en LCU (DECIMAL 12,2, NOT NULL, DEFAULT 0.00, RN-02). */
    @Column(name = "igtf_amount", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal igtfAmount = BigDecimal.ZERO;

    /** Monto total general de la factura en LCU (DECIMAL 12,2, NOT NULL; {@code = subtotal + taxAmount + igtfAmount}). */
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    /** Nombre o razón social del facturado (VARCHAR 150, NOT NULL; resolución {@code MODULO5_BACKEND_SPEC.md §11.7}). */
    @Column(name = "client_name", nullable = false, length = 150)
    private String clientName;

    /** Cédula o RIF del facturado (VARCHAR 30, NOT NULL; resolución {@code MODULO5_BACKEND_SPEC.md §11.7}). */
    @Column(name = "client_tax_id", nullable = false, length = 30)
    private String clientTaxId;

    /** Sello de la tasa de cambio usada en la emisión, Bs/divisa (DECIMAL 12,4, NOT NULL).
     * Snapshot de {@code system_config.exchange_rate} al cobrar, para auditabilidad
     * de comprobantes inmutables (RN-07/RNF-06) y verificación LCU↔FC perpetua
     * (RF-22). Decisión ratificada por el usuario, 27-11-2026:
     * {@code MODULO5_BACKEND_SPEC.md §11.15/§12.5}.
     */
    @Column(name = "exchange_rate", nullable = false, precision = 12, scale = 4)
    private BigDecimal exchangeRate;

    public Invoice() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public CustomerOrder getOrder() {
        return order;
    }

    public void setOrder(CustomerOrder order) {
        this.order = order;
    }

    public CashShift getCashShift() {
        return cashShift;
    }

    public void setCashShift(CashShift cashShift) {
        this.cashShift = cashShift;
    }

    public String getSequentialNumber() {
        return sequentialNumber;
    }

    public void setSequentialNumber(String sequentialNumber) {
        this.sequentialNumber = sequentialNumber;
    }

    public OffsetDateTime getEmissionDate() {
        return emissionDate;
    }

    public void setEmissionDate(OffsetDateTime emissionDate) {
        this.emissionDate = emissionDate;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public void setTaxAmount(BigDecimal taxAmount) {
        this.taxAmount = taxAmount;
    }

    public BigDecimal getIgtfAmount() {
        return igtfAmount;
    }

    public void setIgtfAmount(BigDecimal igtfAmount) {
        this.igtfAmount = igtfAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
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

    public BigDecimal getExchangeRate() {
        return exchangeRate;
    }

    public void setExchangeRate(BigDecimal exchangeRate) {
        this.exchangeRate = exchangeRate;
    }
}
