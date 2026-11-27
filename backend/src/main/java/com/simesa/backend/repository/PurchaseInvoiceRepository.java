package com.simesa.backend.repository;

import com.simesa.backend.model.PurchaseInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Repositorio de la entidad {@link PurchaseInvoice} (tabla {@code purchase_invoices}).
 * M�todos de consulta por proveedor, usuario, n�mero de factura y rango de fechas.
 */
@Repository
public interface PurchaseInvoiceRepository extends JpaRepository<PurchaseInvoice, Integer> {

    List<PurchaseInvoice> findBySupplierId(Integer supplierId);

    List<PurchaseInvoice> findByUserId(Integer userId);

    List<PurchaseInvoice> findByInvoiceNumberContainingIgnoreCase(String invoiceNumber);

    /** Facturas de compra de un rango de fechas por {@code emissionDate} (finder del M2, semántica de rango por {@code LocalDate}, diccionario §3.4). */
    List<PurchaseInvoice> findByEmissionDateBetween(LocalDate start, LocalDate end);

    /** Listado completo ordenado por {@code emissionDate} DESC, desempate {@code id} DESC (M6, §2.2: base del filtrado en servicio para la exportación de compras). */
    List<PurchaseInvoice> findAllByOrderByEmissionDateDescIdDesc();

    List<PurchaseInvoice> findByTotalAmountGreaterThanEqual(BigDecimal minAmount);
}
