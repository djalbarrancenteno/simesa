package com.simesa.backend.repository;

import com.simesa.backend.model.Invoice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio JPA de la entidad {@link Invoice} (tabla {@code invoices}).
 * <p>
 * Consultas m�nimas del M�dulo 5 ({@code MODULO5_BACKEND_SPEC.md �2.9}). El correlativo
 * {@code FAC-%06d} (RN-03) se asigna con bloqueo pesimista sobre el m�ximo:
 * {@link #findTopByOrderBySequentialNumberDesc(Pageable)} con
 * {@code @Lock(PESSIMISTIC_WRITE)}; el relleno a 6 d�gitos hace v�lida la ordenaci�n
 * lexicogr�fica y la restricción {@code uk_invoices_sequential_number} es la red de
 * seguridad de concurrencia ({@code MODULO5_BACKEND_SPEC.md �4.4.4}).
 */
@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Integer> {

    /** Facturas de un turno de caja (listado y arqueo). */
    List<Invoice> findByCashShiftId(Integer cashShiftId);

    /** Facturas de una comanda (filtro del listado). */
    List<Invoice> findByOrderId(Integer orderId);

    /** Listado general ordenado por {@code emissionDate} DESC, desempate {@code id} DESC (�4.5.1). */
    List<Invoice> findAllByOrderByEmissionDateDescIdDesc();

    /**
     * �ltimo correlativo emitido con bloqueo pesimista de escritura (RN-03, �4.4.4 regla 1):
     * serializa la asignaci�n consecutiva sin saltos en la instancia LAN �nica.
     * El consumo es {@code findTopByOrderBySequentialNumberDesc(PageRequest.of(0, 1))}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i order by i.sequentialNumber desc")
    List<Invoice> findTopByOrderBySequentialNumberDesc(Pageable pageable);

    /** Cantidad de facturas emitidas por un turno (resumen de caja). */
    long countByCashShiftId(Integer cashShiftId);
}
