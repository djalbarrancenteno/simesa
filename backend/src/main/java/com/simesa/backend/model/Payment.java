package com.simesa.backend.model;

import com.simesa.backend.model.enums.PaymentMethod;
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

/**
 * Entidad JPA de la tabla {@code payments} (Diccionario de Datos §6.4).
 * <p>
 * Pagos parciales o totales de una factura con soporte de pagos mixtos y
 * vueltos (RF-23). Los montos registrados cubren el total de la precuenta; el
 * IGTF es un recargo adicional cobrado siempre en efectivo local, fuera de
 * estos montos ({@code MODULO5_BACKEND_SPEC.md §6.2/§11.5}). El vuelto se
 * registra solo en el último pago en efectivo del cobro.
 * <p>
 * Trazabilidad: RF-23, RN-02, CH-M05-04, {@code MODULO5_BACKEND_SPEC.md §2.5}.
 */
@Entity
@Table(
    name = "payments",
    indexes = {
        @Index(name = "idx_payments_invoice_id", columnList = "invoice_id")
    }
)
public class Payment extends Auditable {

    /** Identificador único autoincremental del pago (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Factura liquidada (FK {@code fk_payments_invoice_id} → {@code invoices.id}, NOT NULL, RESTRICT). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "invoice_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_payments_invoice_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Invoice invoice;

    /** Método de pago (ENUM {@code PaymentMethod}, VARCHAR 50, NOT NULL). */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 50)
    private PaymentMethod paymentMethod;

    /** Monto pagado en moneda local / LCU (DECIMAL 12,2, NOT NULL, DEFAULT 0.00, {@code >= 0}). */
    @Column(name = "amount_paid_lcu", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal amountPaidLcu = BigDecimal.ZERO;

    /** Monto pagado en divisas (DECIMAL 12,2, NOT NULL, DEFAULT 0.00, {@code >= 0}). */
    @Column(name = "amount_paid_fc", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal amountPaidFc = BigDecimal.ZERO;

    /** Número de referencia de transacción bancaria o pago móvil (VARCHAR 100, NULL).
     * Obligatorio (no vacío) en métodos electrónicos (RF-23); sin verificación
     * externa (límite docx §1.2, {@code MODULO5_BACKEND_SPEC.md §11.21}).
     */
    @Column(name = "reference_number", length = 100)
    private String referenceNumber;

    /** Vuelto entregado en moneda local (DECIMAL 12,2, NOT NULL, DEFAULT 0.00).
     * Se registra solo en el último pago en efectivo del cobro
     * ({@code MODULO5_BACKEND_SPEC.md §6.2 paso 8}).
     */
    @Column(name = "change_given_lcu", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal changeGivenLcu = BigDecimal.ZERO;

    /** Vuelto entregado en divisas (DECIMAL 12,2, NOT NULL, DEFAULT 0.00). Misma regla que {@code changeGivenLcu}. */
    @Column(name = "change_given_fc", nullable = false, precision = 12, scale = 2, columnDefinition = "DECIMAL(12,2) DEFAULT 0.00")
    private BigDecimal changeGivenFc = BigDecimal.ZERO;

    public Payment() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public void setInvoice(Invoice invoice) {
        this.invoice = invoice;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public BigDecimal getAmountPaidLcu() {
        return amountPaidLcu;
    }

    public void setAmountPaidLcu(BigDecimal amountPaidLcu) {
        this.amountPaidLcu = amountPaidLcu;
    }

    public BigDecimal getAmountPaidFc() {
        return amountPaidFc;
    }

    public void setAmountPaidFc(BigDecimal amountPaidFc) {
        this.amountPaidFc = amountPaidFc;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public BigDecimal getChangeGivenLcu() {
        return changeGivenLcu;
    }

    public void setChangeGivenLcu(BigDecimal changeGivenLcu) {
        this.changeGivenLcu = changeGivenLcu;
    }

    public BigDecimal getChangeGivenFc() {
        return changeGivenFc;
    }

    public void setChangeGivenFc(BigDecimal changeGivenFc) {
        this.changeGivenFc = changeGivenFc;
    }
}
