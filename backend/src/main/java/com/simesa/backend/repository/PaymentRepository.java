package com.simesa.backend.repository;

import com.simesa.backend.model.Payment;
import com.simesa.backend.model.enums.PaymentMethod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio JPA de la entidad {@link Payment} (tabla {@code payments}).
 * <p>
 * Consultas m�nimas del M�dulo 5 ({@code MODULO5_BACKEND_SPEC.md �2.9}): detalle de
 * pagos de una factura y agregaci�n por m�todo para el arqueo del turno ({@code �6.4},
 * v�a join con {@code invoices.cash_shift_id}).
 */
@Repository
public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    /** Pagos de una factura (detalle, arqueo y resumen de caja), orden {@code id} ASC. */
    List<Payment> findByInvoiceId(Integer invoiceId);

    /** Pagos de un m�todo concreto dentro de un turno de caja (join con invoices, {@code �6.4}). */
    @Query("select p from Payment p where p.invoice.cashShift.id = :cashShiftId "
            + "and p.paymentMethod = :paymentMethod order by p.id asc")
    List<Payment> findByCashShiftIdAndPaymentMethod(@Param("cashShiftId") Integer cashShiftId,
                                                    @Param("paymentMethod") PaymentMethod paymentMethod);
}
