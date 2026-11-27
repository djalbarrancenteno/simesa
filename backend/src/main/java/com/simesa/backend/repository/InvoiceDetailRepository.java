package com.simesa.backend.repository;

import com.simesa.backend.model.InvoiceDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio JPA de la entidad {@link InvoiceDetail} (tabla {@code invoice_details}).
 * <p>
 * Consulta m�nima del M�dulo 5 ({@code MODULO5_BACKEND_SPEC.md �2.9}): snapshot de
 * l�neas facturadas, nunca recalculado; el orden {@code id} ASC de la respuesta se
 * aplica en la capa de servicio sobre el resultado de esta consulta.
 */
@Repository
public interface InvoiceDetailRepository extends JpaRepository<InvoiceDetail, Integer> {

    /** L�neas facturadas de una factura (snapshot; detalle y anulaci�n). */
    List<InvoiceDetail> findByInvoiceId(Integer invoiceId);
}
