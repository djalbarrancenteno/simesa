package com.simesa.backend.repository;

import com.simesa.backend.model.PurchaseDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio de la entidad {@link PurchaseDetail} (tabla {@code purchase_details}).
 * M�todos de consulta por factura e insumo.
 */
@Repository
public interface PurchaseDetailRepository extends JpaRepository<PurchaseDetail, Integer> {

    List<PurchaseDetail> findByInvoiceId(Integer invoiceId);

    List<PurchaseDetail> findBySupplyId(Integer supplyId);

    List<PurchaseDetail> findByInvoiceIdAndSupplyId(Integer invoiceId, Integer supplyId);
}
