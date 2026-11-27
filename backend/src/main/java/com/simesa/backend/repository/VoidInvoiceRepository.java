package com.simesa.backend.repository;

import com.simesa.backend.model.VoidInvoice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repositorio JPA de la entidad {@link VoidInvoice} (tabla {@code void_invoices}).
 * <p>
 * Consultas m�nimas del M�dulo 5 ({@code MODULO5_BACKEND_SPEC.md �2.9}). La nota de
 * anulaci�n emite su correlativo propio {@code ANU-%06d} (RN-03, decisi�n ratificada
 * por el usuario, {@code �11.16}): {@link #findTopByOrderBySequentialNumberDesc(Pageable)}
 * con {@code @Lock(PESSIMISTIC_WRITE)} asigna la serie propia, consecutiva y sin saltos;
 * {@code uk_void_invoices_sequential_number} es la red de seguridad.
 */
@Repository
public interface VoidInvoiceRepository extends JpaRepository<VoidInvoice, Integer> {

    /** Nota de anulaci�n de una factura (0..1 filas; derivaci�n de {@code voided}). */
    List<VoidInvoice> findByInvoiceId(Integer invoiceId);

    /** Verifica si la factura ya fue anulada (idempotencia 409, {@code �4.6}). */
    boolean existsByInvoiceId(Integer invoiceId);

    /** Notas de anulaci�n de varias facturas (exclusi�n de anuladas en resumen/arqueo, {@code �6.5}). */
    List<VoidInvoice> findByInvoiceIdIn(Collection<Integer> invoiceIds);

    /**
     * �ltimo correlativo {@code ANU-} emitido con bloqueo pesimista de escritura
     * (RN-03 por serie, {@code �4.6} regla 5). El consumo es
     * {@code findTopByOrderBySequentialNumberDesc(PageRequest.of(0, 1))}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VoidInvoice v order by v.sequentialNumber desc")
    List<VoidInvoice> findTopByOrderBySequentialNumberDesc(Pageable pageable);
}
