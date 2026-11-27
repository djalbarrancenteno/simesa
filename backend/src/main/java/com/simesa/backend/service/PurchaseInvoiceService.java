package com.simesa.backend.service;

import com.simesa.backend.dto.PurchaseDetailRequest;
import com.simesa.backend.dto.PurchaseDetailResponse;
import com.simesa.backend.dto.PurchaseInvoiceRequest;
import com.simesa.backend.dto.PurchaseInvoiceResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.PurchaseDetail;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.PurchaseDetailRepository;
import com.simesa.backend.repository.PurchaseInvoiceRepository;
import com.simesa.backend.repository.SupplierRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Registro de facturas de compra con cálculo de costo promedio ponderado
 * (CH-M02-08, RF-27). Todo el registro se ejecuta en una sola transacción.
 */
@Service
public class PurchaseInvoiceService {

    private final PurchaseInvoiceRepository purchaseInvoiceRepository;
    private final PurchaseDetailRepository purchaseDetailRepository;
    private final SupplierRepository supplierRepository;
    private final SupplyRepository supplyRepository;
    private final UserRepository userRepository;

    public PurchaseInvoiceService(PurchaseInvoiceRepository purchaseInvoiceRepository,
                                  PurchaseDetailRepository purchaseDetailRepository,
                                  SupplierRepository supplierRepository,
                                  SupplyRepository supplyRepository,
                                  UserRepository userRepository) {
        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
        this.purchaseDetailRepository = purchaseDetailRepository;
        this.supplierRepository = supplierRepository;
        this.supplyRepository = supplyRepository;
        this.userRepository = userRepository;
    }

    /**
     * Registra una factura de compra con sus detalles (RF-27).
     * <p>
     * Para cada detalle:
     * <ol>
     *   <li>{@code cantidadBase = quantity_purchased * conversion_factor}.</li>
     *   <li>{@code nuevoCostoPromedio = (stock * unit_cost + cantidadBase * unitCost)
     *       / (stock + cantidadBase)}.</li>
     *   <li>Actualiza {@code supply.unit_cost} y {@code supply.stock_current}.</li>
     * </ol>
     * Si algún insumo o proveedor no existe, falla toda la factura (transacción).
     *
     * @param userId id del administrador que registra la compra (auditoría, desde contexto de seguridad)
     */
    @Transactional
    public PurchaseInvoiceResponse createPurchaseInvoice(PurchaseInvoiceRequest request, Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));

        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setSupplier(requireSupplier(request.supplierId()));
        invoice.setInvoiceNumber(request.invoiceNumber());
        invoice.setEmissionDate(request.emissionDate());
        invoice.setTotalAmount(request.totalAmount());
        invoice.setUser(user);

        // Se guarda primero la cabecera para obtener el id de factura en los detalles.
        PurchaseInvoice savedInvoice = purchaseInvoiceRepository.saveAndFlush(invoice);

        List<PurchaseDetail> details = new ArrayList<>();
        for (PurchaseDetailRequest dr : request.details()) {
            Supply supply = requireSupply(dr.supplyId());

            BigDecimal conversionFactor = supply.getConversionFactor() == null ? BigDecimal.ONE
                    : supply.getConversionFactor();
            BigDecimal cantidadBase = dr.quantityPurchased().multiply(conversionFactor);

            BigDecimal stockActual = supply.getStockCurrent() == null ? BigDecimal.ZERO : supply.getStockCurrent();
            BigDecimal costoActual = supply.getUnitCost() == null ? BigDecimal.ZERO : supply.getUnitCost();
            BigDecimal denominador = stockActual.add(cantidadBase);

            // RF-27: costo promedio ponderado por unidad base.
            BigDecimal nuevoCostoPromedio;
            if (denominador.compareTo(BigDecimal.ZERO) <= 0) {
                nuevoCostoPromedio = dr.unitCost();
            } else {
                nuevoCostoPromedio = stockActual.multiply(costoActual)
                        .add(cantidadBase.multiply(dr.unitCost()))
                        .divide(denominador, 4, RoundingMode.HALF_UP);
            }

            supply.setUnitCost(nuevoCostoPromedio);
            supply.setStockCurrent(stockActual.add(cantidadBase));
            supplyRepository.save(supply);

            PurchaseDetail detail = new PurchaseDetail();
            detail.setInvoice(savedInvoice);
            detail.setSupply(supply);
            detail.setQuantityPurchased(dr.quantityPurchased());
            detail.setUnitCost(dr.unitCost());
            details.add(detail);
        }

        purchaseDetailRepository.saveAll(details);
        purchaseDetailRepository.flush();

        List<PurchaseDetailResponse> detailResponses = details.stream()
                .map(PurchaseDetailResponse::from)
                .toList();

        return PurchaseInvoiceResponse.from(
                savedInvoice,
                savedInvoice.getSupplier().getName(),
                savedInvoice.getUser().getId(),
                detailResponses);
    }

    /** Listar facturas de compra con filtros opcionales. */
    @Transactional(readOnly = true)
    public List<PurchaseInvoiceResponse> listPurchaseInvoices(Integer supplierId,
                                                              Integer userId,
                                                              LocalDate fromDate,
                                                              LocalDate toDate) {
        List<PurchaseInvoice> invoices = purchaseInvoiceRepository.findAll().stream()
                .filter(i -> supplierId == null || i.getSupplier().getId().equals(supplierId))
                .filter(i -> userId == null || i.getUser().getId().equals(userId))
                .filter(i -> fromDate == null || !i.getEmissionDate().isBefore(fromDate))
                .filter(i -> toDate == null || !i.getEmissionDate().isAfter(toDate))
                .toList();
        return invoices.stream()
                .map(this::toResponseWithDetails)
                .toList();
    }

    /** Obtener factura de compra con sus detalles (404 si no existe). */
    @Transactional(readOnly = true)
    public PurchaseInvoiceResponse getPurchaseInvoice(Integer id) {
        PurchaseInvoice invoice = purchaseInvoiceRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Factura de compra no encontrada"));
        return toResponseWithDetails(invoice);
    }

    private PurchaseInvoiceResponse toResponseWithDetails(PurchaseInvoice invoice) {
        List<PurchaseDetailResponse> detailResponses = purchaseDetailRepository.findByInvoiceId(invoice.getId()).stream()
                .map(PurchaseDetailResponse::from)
                .toList();
        return PurchaseInvoiceResponse.from(
                invoice,
                invoice.getSupplier().getName(),
                invoice.getUser().getId(),
                detailResponses);
    }

    private Supplier requireSupplier(Integer id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Proveedor no encontrado: " + id));
    }

    private Supply requireSupply(Integer id) {
        return supplyRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado: " + id));
    }
}
