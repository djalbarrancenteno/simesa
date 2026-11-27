package com.simesa.backend.service;

import com.simesa.backend.dto.CollectPaymentRequest;
import com.simesa.backend.dto.CompanyResponse;
import com.simesa.backend.dto.InvoiceResponse;
import com.simesa.backend.dto.PaymentRequestItem;
import com.simesa.backend.dto.PrebillItemResponse;
import com.simesa.backend.dto.PrebillResponse;
import com.simesa.backend.dto.VoidInvoiceRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.InvoiceDetail;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.InventoryAction;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.CustomerOrderRepository;
import com.simesa.backend.repository.InventoryAdjustmentRepository;
import com.simesa.backend.repository.InvoiceDetailRepository;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.ItemModifierRepository;
import com.simesa.backend.repository.OrderItemRepository;
import com.simesa.backend.repository.PaymentRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyRepository;
import com.simesa.backend.repository.SystemConfigRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Motor de liquidaci�n, cobro mixto, IGTF y facturaci�n del M�dulo 5
 * (RF-21, RF-22, RF-23, RF-24, RF-35; RN-01, RN-02, RN-03, RN-06, RN-07, RN-08).
 * <p>
 * Trazabilidad: {@code MODULO5_BACKEND_SPEC.md §§4.3-4.6, §6.2, §6.3, §6.5}.
 * El orden normativo del cobro es subtotal → IVA → total de precuenta → IGTF →
 * vuelto (diagrama verificado por el usuario del producto, §12.1).
 */
@Service
public class InvoiceService {

    /** Serie propia de las notas de anulaci�n (decisi�n ratificada §11.16). */
    private static final String VOID_SERIES = "ANU-%06d";

    private final InvoiceRepository invoiceRepository;
    private final InvoiceDetailRepository invoiceDetailRepository;
    private final PaymentRepository paymentRepository;
    private final VoidInvoiceRepository voidInvoiceRepository;
    private final CashShiftRepository cashShiftRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final CustomerOrderRepository customerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ItemModifierRepository itemModifierRepository;
    private final OrderService orderService;
    private final ProductRepository productRepository;
    private final RecipeRepository recipeRepository;
    private final SupplyRepository supplyRepository;
    private final InventoryAdjustmentRepository inventoryAdjustmentRepository;
    private final UserRepository userRepository;

    /** Resultado de la precuenta: respuesta + flag de idempotencia (201 nueva vs 200 recalculada). */
    public record PrebillResult(PrebillResponse response, boolean created) {
    }

    public InvoiceService(InvoiceRepository invoiceRepository,
                          InvoiceDetailRepository invoiceDetailRepository,
                          PaymentRepository paymentRepository,
                          VoidInvoiceRepository voidInvoiceRepository,
                          CashShiftRepository cashShiftRepository,
                          SystemConfigRepository systemConfigRepository,
                          CustomerOrderRepository customerOrderRepository,
                          OrderItemRepository orderItemRepository,
                          ItemModifierRepository itemModifierRepository,
                          OrderService orderService,
                          ProductRepository productRepository,
                          RecipeRepository recipeRepository,
                          SupplyRepository supplyRepository,
                          InventoryAdjustmentRepository inventoryAdjustmentRepository,
                          UserRepository userRepository) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceDetailRepository = invoiceDetailRepository;
        this.paymentRepository = paymentRepository;
        this.voidInvoiceRepository = voidInvoiceRepository;
        this.cashShiftRepository = cashShiftRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.customerOrderRepository = customerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.itemModifierRepository = itemModifierRepository;
        this.orderService = orderService;
        this.productRepository = productRepository;
        this.recipeRepository = recipeRepository;
        this.supplyRepository = supplyRepository;
        this.inventoryAdjustmentRepository = inventoryAdjustmentRepository;
        this.userRepository = userRepository;
    }

    // -------------------------------------------------------------------------
    // Precuenta (RF-21, §4.3)
    // -------------------------------------------------------------------------

    /**
     * Genera la precuenta de una comanda, <b>idempotente</b>:
     * {@code OPEN}/{@code SENT} ⇒ delega la transición {@code →PREBILL} en
     * {@link OrderService} (RN-01, custodia, mesa {@code TO_BILL}) y responde 201;
     * ya {@code PREBILL} ⇒ responde 200 con la precuenta recalculada, sin persistir
     * nada (es una vista calculada; la persistencia es el estado de la comanda).
     * La precuenta excluye los ítems anulados y expone {@code igtfAmount = 0.00} con la
     * al�cuota {@code igtfRate} informativa (RN-02, §6.2 paso 5).
     */
    @Transactional
    public PrebillResult generatePrebill(Integer orderId, Integer userId, String role) {
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        List<OrderItem> activeItems = activeItems(orderId);
        if (activeItems.isEmpty()) {
            throw ApiException.conflict("La comanda no tiene ítems para facturar");
        }
        boolean created = false;
        if (order.getStatus() == OrderStatus.OPEN || order.getStatus() == OrderStatus.SENT) {
            // Delegación íntegra de la transición (RN-01, custodia, matriz M3 §7.2, mesa TO_BILL).
            orderService.applyStatusTransition(orderId, OrderStatus.PREBILL, userId, role, null);
            created = true;
        } else if (order.getStatus() == OrderStatus.PAID) {
            throw ApiException.conflict("No se puede modificar una comanda cobrada");
        } else if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("No se puede modificar una comanda anulada");
        }
        PrebillResponse response = buildPrebill(order, activeItems, requireConfig());
        return new PrebillResult(response, created);
    }

    /** Vista calculada de la precuenta (§6.2 pasos 1-3 + equivalentes FC + bloque company). */
    private PrebillResponse buildPrebill(CustomerOrder order, List<OrderItem> activeItems, SystemConfig config) {
        List<PrebillItemResponse> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem item : sortedById(activeItems)) {
            BigDecimal modifiersTotal = modifiersTotal(item.getId());
            BigDecimal unitPrice = money(item.getUnitPrice());
            BigDecimal lineTotal = BigDecimal.valueOf(item.getQuantity())
                    .multiply(unitPrice.add(modifiersTotal))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);
            items.add(new PrebillItemResponse(
                    item.getProduct() != null ? item.getProduct().getName() : null,
                    item.getQuantity(),
                    unitPrice,
                    modifiersTotal,
                    lineTotal));
        }
        subtotal = money(subtotal);
        BigDecimal taxAmount = percentageOf(subtotal, config.getIvaPercentage());
        BigDecimal totalAmount = subtotal.add(taxAmount);
        BigDecimal exchangeRate = config.getExchangeRate();
        return new PrebillResponse(
                order.getId(),
                order.getTable() != null ? order.getTable().getNumberIdentifier() : null,
                order.getDinersCount(),
                order.getClientName(),
                order.getClientTaxId(),
                items,
                subtotal,
                config.getIvaPercentage(),
                taxAmount,
                config.getIgtfPercentage(),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                totalAmount,
                exchangeRate,
                toFc(subtotal, exchangeRate),
                toFc(taxAmount, exchangeRate),
                toFc(totalAmount, exchangeRate),
                CompanyResponse.from(config),
                OrderStatus.PREBILL,
                OrderStatus.PREBILL.getLabel());
    }

    // -------------------------------------------------------------------------
    // Cobro (RF-23, RF-24, §4.4) — transaccional y atómico (§4.4.4)
    // -------------------------------------------------------------------------

    /**
     * Reglas EN ORDEN (§4.4.3, primera falla gana) y efecto atómico (§4.4.4):
     * comanda 404 → RN-08 turno OPEN del autenticado (409) → estado (solo
     * {@code PREBILL} continúa) → RN-01 revalidada + ítems no anulados → coherencia
     * por método (400) → liquidación §6.2 → cobertura → vuelto → correlativo
     * {@code FAC-%06d} con bloqueo pesimista → {@code Invoice} con tasa sellada
     * (§11.15) + {@code InvoiceDetail} por ítem no anulado + {@code Payment} por
     * elemento (vuelto solo en el �ltimo efectivo) → transición
     * {@code PREBILL→PAID} delegada a {@link OrderService} (mesa {@code AVAILABLE}).
     * El cliente nunca env�a correlativos ni tasa (RN-03, §11.15).
     */
    @Transactional
    public InvoiceResponse collectPayment(Integer orderId, CollectPaymentRequest request,
                                          Integer userId, String role) {
        List<PaymentRequestItem> payments = request.payments();
        if (payments == null || payments.isEmpty()) {
            throw ApiException.badRequest("Debe indicar al menos un método de pago");
        }
        if (payments.size() > 10) {
            throw ApiException.badRequest("El número de pagos excede el máximo de 10");
        }

        // Regla 1: la comanda existe.
        CustomerOrder order = customerOrderRepository.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));

        // Regla 2: RN-08 — turno OPEN del usuario autenticado (cashier Y admin, §11.23).
        List<CashShift> openShifts = cashShiftRepository
                .findTopByUserIdAndStatusOrderByOpenedAtDesc(userId, CashShiftStatus.OPEN);
        if (openShifts.isEmpty()) {
            throw ApiException.conflict("No tiene un turno de caja abierto");
        }
        CashShift cashShift = openShifts.get(0);

        // Regla 3: estado — solo PREBILL continúa (§11.9, sin auto-prebill).
        if (order.getStatus() == OrderStatus.OPEN || order.getStatus() == OrderStatus.SENT) {
            throw ApiException.conflict("La comanda debe estar en estado PREBILL antes del cobro");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            throw ApiException.conflict("No se puede modificar una comanda cobrada");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw ApiException.conflict("No se puede modificar una comanda anulada");
        }

        // Regla 4: RN-01 revalidada dentro de la transacción + al menos un ítem no anulado.
        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        List<OrderItem> activeItems = new ArrayList<>();
        for (OrderItem item : items) {
            if (item.getStatus() == ItemStatus.PENDING || item.getStatus() == ItemStatus.PREPARING) {
                throw ApiException.conflict("No se puede cobrar: existen ítems pendientes o en preparación");
            }
            if (item.getStatus() != ItemStatus.CANCELLED) {
                activeItems.add(item);
            }
        }
        if (activeItems.isEmpty()) {
            throw ApiException.conflict("La comanda no tiene ítems para facturar");
        }

        // Regla 5: coherencia por método (RF-23; 400 con literales §4.8).
        validatePaymentCoherence(payments);

        // Moneda del vuelto (§11.8; default según §6.2 paso 8a).
        String changeCurrency = resolveChangeCurrency(request.changeCurrency(), payments);

        // Regla 6: liquidación §6.2 con par�metros vigentes de system_config.
        SystemConfig config = requireConfig();
        BigDecimal exchangeRate = config.getExchangeRate();

        List<OrderItem> sortedItems = sortedById(activeItems);
        BigDecimal subtotal = BigDecimal.ZERO;
        Map<Integer, BigDecimal> effectivePrices = new HashMap<>();
        for (OrderItem item : sortedItems) {
            BigDecimal unitPriceEffective = money(item.getUnitPrice()).add(modifiersTotal(item.getId()))
                    .setScale(2, RoundingMode.HALF_UP);
            effectivePrices.put(item.getId(), unitPriceEffective);
            subtotal = subtotal.add(BigDecimal.valueOf(item.getQuantity()).multiply(unitPriceEffective));
        }
        subtotal = money(subtotal);
        BigDecimal taxAmount = percentageOf(subtotal, config.getIvaPercentage());
        BigDecimal prebillTotal = subtotal.add(taxAmount);

        BigDecimal igtfBaseFc = BigDecimal.ZERO;
        BigDecimal paidLcu = BigDecimal.ZERO;
        BigDecimal paidFc = BigDecimal.ZERO;
        BigDecimal cashPaidLcu = BigDecimal.ZERO;
        BigDecimal cashPaidFc = BigDecimal.ZERO;
        int lastCashIndex = -1;
        for (int i = 0; i < payments.size(); i++) {
            PaymentRequestItem payment = payments.get(i);
            BigDecimal lcu = money(payment.amountPaidLcu());
            BigDecimal fc = money(payment.amountPaidFc());
            if (payment.paymentMethod() == PaymentMethod.CASH_FC) {
                igtfBaseFc = igtfBaseFc.add(fc);
                cashPaidFc = cashPaidFc.add(fc);
            }
            if (payment.paymentMethod() == PaymentMethod.CASH_LCU) {
                cashPaidLcu = cashPaidLcu.add(lcu);
            }
            paidLcu = paidLcu.add(lcu);
            paidFc = paidFc.add(fc);
            if (payment.paymentMethod() == PaymentMethod.CASH_LCU
                    || payment.paymentMethod() == PaymentMethod.CASH_FC) {
                lastCashIndex = i;
            }
        }
        // Paso 5: IGTF sobre efectivo en divisas, cobrado EN LCU y aparte de los montos
        // registrados (§11.5; verificado por el usuario del producto, §12.1).
        BigDecimal igtfAmount = igtfBaseFc.multiply(exchangeRate)
                .multiply(percentageFactor(config.getIgtfPercentage()))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = prebillTotal.add(igtfAmount);

        // Regla 7: cobertura contra el total de la precuenta (RF-23; §11.5).
        BigDecimal covered = paidLcu.add(paidFc.multiply(exchangeRate)).setScale(2, RoundingMode.HALF_UP);
        if (covered.compareTo(prebillTotal) < 0) {
            throw ApiException.conflict("El monto pagado no cubre el total adeudado");
        }

        // Regla 8: vuelto (§6.2 paso 8a) + restricción 8b.
        BigDecimal changeTotal = covered.add(igtfAmount).subtract(totalAmount)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal changeGivenLcu = BigDecimal.ZERO;
        BigDecimal changeGivenFc = BigDecimal.ZERO;
        if (changeTotal.compareTo(BigDecimal.ZERO) > 0) {
            if (lastCashIndex < 0) {
                throw ApiException.conflict("El vuelto excede el efectivo entregado");
            }
            if ("FC".equals(changeCurrency)) {
                BigDecimal changeFc = changeTotal.divide(exchangeRate, 2, RoundingMode.HALF_UP);
                if (changeFc.compareTo(cashPaidFc) > 0) {
                    throw ApiException.conflict("El vuelto excede el efectivo entregado");
                }
                changeGivenFc = changeFc;
            } else {
                // Restricción 8b: changeGivenLcu ≤ Σ amountPaidLcu + igtfAmount (§6.2).
                if (changeTotal.compareTo(cashPaidLcu.add(igtfAmount)) > 0) {
                    throw ApiException.conflict("El vuelto excede el efectivo entregado");
                }
                changeGivenLcu = changeTotal;
            }
        }

        // Efecto atómico §4.4.4: correlativo (regla 1), factura (regla 2), detalles (3),
        // pagos (4), transición (5) — en ese orden, en una sola transacción.
        String sequentialNumber = nextSequentialNumber();
        Invoice invoice = new Invoice();
        invoice.setOrder(order);
        invoice.setCashShift(cashShift);
        invoice.setSequentialNumber(sequentialNumber);
        invoice.setEmissionDate(OffsetDateTime.now(ZoneOffset.UTC));
        invoice.setSubtotal(subtotal);
        invoice.setTaxAmount(taxAmount);
        invoice.setIgtfAmount(igtfAmount);
        invoice.setTotalAmount(totalAmount);
        // Sello de la tasa usada en la emisión: snapshot de system_config (§11.15).
        invoice.setExchangeRate(exchangeRate);
        invoice.setClientName(resolveClientName(request.clientName(), order.getClientName()));
        invoice.setClientTaxId(resolveClientTaxId(request.clientTaxId(), order.getClientTaxId()));
        invoice.setSyncStatus("SYNCED");
        Invoice savedInvoice = invoiceRepository.save(invoice);

        List<InvoiceDetail> savedDetails = new ArrayList<>();
        for (OrderItem item : sortedItems) {
            InvoiceDetail detail = new InvoiceDetail();
            detail.setInvoice(savedInvoice);
            detail.setProductName(item.getProduct() != null ? item.getProduct().getName() : null);
            detail.setQuantity(item.getQuantity());
            BigDecimal unitPriceEffective = effectivePrices.get(item.getId());
            detail.setUnitPrice(unitPriceEffective);
            detail.setSubtotal(BigDecimal.valueOf(item.getQuantity()).multiply(unitPriceEffective)
                    .setScale(2, RoundingMode.HALF_UP));
            detail.setSyncStatus("SYNCED");
            savedDetails.add(invoiceDetailRepository.save(detail));
        }

        List<Payment> savedPayments = new ArrayList<>();
        for (int i = 0; i < payments.size(); i++) {
            PaymentRequestItem paymentRequest = payments.get(i);
            Payment payment = new Payment();
            payment.setInvoice(savedInvoice);
            payment.setPaymentMethod(paymentRequest.paymentMethod());
            payment.setAmountPaidLcu(money(paymentRequest.amountPaidLcu()));
            payment.setAmountPaidFc(money(paymentRequest.amountPaidFc()));
            payment.setReferenceNumber(paymentRequest.referenceNumber());
            // Vueltos SOLO en el �ltimo pago en efectivo del arreglo (§6.2 paso 8).
            if (i == lastCashIndex) {
                payment.setChangeGivenLcu(changeGivenLcu);
                payment.setChangeGivenFc(changeGivenFc);
            }
            payment.setSyncStatus("SYNCED");
            savedPayments.add(paymentRepository.save(payment));
        }

        // Transición PREBILL→PAID delegada (único punto de escritura de estado; mesa AVAILABLE, RN-06).
        orderService.applyStatusTransition(orderId, OrderStatus.PAID, userId, role, null);

        return InvoiceResponse.from(savedInvoice, savedDetails, savedPayments, null);
    }

    /**
     * Coherencia por m�todo (§4.4.3 regla 5, RF-23; literales §4.8): {@code CASH_LCU}
     * exige LCU &gt; 0 y sin FC; {@code CASH_FC} exige FC &gt; 0 y sin LCU;
     * electr�nicos en LCU con {@code referenceNumber} no vac�o (sin verificación
     * externa, límite docx §1.2).
     */
    private void validatePaymentCoherence(List<PaymentRequestItem> payments) {
        for (PaymentRequestItem payment : payments) {
            if (payment.paymentMethod() == null) {
                throw ApiException.badRequest("El método de pago es obligatorio");
            }
            BigDecimal lcu = payment.amountPaidLcu();
            BigDecimal fc = payment.amountPaidFc();
            if ((lcu != null && lcu.compareTo(BigDecimal.ZERO) < 0)
                    || (fc != null && fc.compareTo(BigDecimal.ZERO) < 0)) {
                throw ApiException.badRequest("Los montos del pago no pueden ser negativos");
            }
            boolean hasLcu = lcu != null && lcu.compareTo(BigDecimal.ZERO) > 0;
            boolean hasFc = fc != null && fc.compareTo(BigDecimal.ZERO) > 0;
            switch (payment.paymentMethod()) {
                case CASH_LCU -> {
                    if (!hasLcu) {
                        throw ApiException.badRequest("El pago en efectivo local debe indicar un monto en moneda local");
                    }
                    if (hasFc) {
                        throw ApiException.badRequest("El pago en efectivo local no puede registrar monto en divisas");
                    }
                }
                case CASH_FC -> {
                    if (!hasFc) {
                        throw ApiException.badRequest("El pago en efectivo en divisas debe indicar un monto en divisas");
                    }
                    if (hasLcu) {
                        throw ApiException.badRequest("El pago en divisas no puede registrar monto en moneda local");
                    }
                }
                case DEBIT_CARD, CREDIT_CARD, TRANSFER, MOBILE_PAYMENT -> {
                    if (!hasLcu) {
                        throw ApiException.badRequest("Los pagos electrónicos se registran en moneda local");
                    }
                    if (hasFc) {
                        throw ApiException.badRequest("Los pagos electrónicos se registran en moneda local");
                    }
                    if (payment.referenceNumber() == null || payment.referenceNumber().isBlank()) {
                        throw ApiException.badRequest("El número de referencia es obligatorio para pagos electrónicos");
                    }
                }
            }
        }
    }

    /**
     * Moneda del vuelto ({@code "LCU"} | {@code "FC"}, §11.8). Default cuando el
     * request omite el campo: la moneda del �ltimo pago en efectivo del arreglo si es
     * {@code CASH_FC}, o {@code "LCU"} en cualquier otro caso (f�rmula §6.2 paso 8a).
     */
    private String resolveChangeCurrency(String changeCurrency, List<PaymentRequestItem> payments) {
        if (changeCurrency == null) {
            String lastCashCurrency = "LCU";
            for (PaymentRequestItem payment : payments) {
                if (payment.paymentMethod() == PaymentMethod.CASH_LCU) {
                    lastCashCurrency = "LCU";
                } else if (payment.paymentMethod() == PaymentMethod.CASH_FC) {
                    lastCashCurrency = "FC";
                }
            }
            return lastCashCurrency;
        }
        if ("LCU".equals(changeCurrency) || "FC".equals(changeCurrency)) {
            return changeCurrency;
        }
        throw ApiException.badRequest("La moneda del vuelto debe ser LCU o FC");
    }

    // -------------------------------------------------------------------------
    // Consultas (RF-24/RNF-06, §4.5)
    // -------------------------------------------------------------------------

    /**
     * Lista facturas con filtros combinables ({@code cashShiftId}, {@code orderId}),
     * orden {@code emissionDate} DESC con desempate {@code id} DESC. El cajero solo
     * consulta facturas de SUS turnos (filtro impl�cito §11.24): un turno ajeno
     * devuelve lista vac�a (sin 403, para no filtrar existencia); filtros con recursos
     * inexistentes responden 404 (coherente con M3 §4.3.3).
     */
    @Transactional(readOnly = true)
    public List<InvoiceResponse> getInvoices(Integer cashShiftId, Integer orderId,
                                             Integer authUserId, String role) {
        boolean cashier = "cashier".equals(role);
        if (cashShiftId != null) {
            CashShift shift = cashShiftRepository.findById(cashShiftId)
                    .orElseThrow(() -> ApiException.notFound("Turno de caja no encontrado"));
            if (cashier && (shift.getUser() == null || !shift.getUser().getId().equals(authUserId))) {
                return List.of();
            }
        }
        if (orderId != null) {
            customerOrderRepository.findById(orderId)
                    .orElseThrow(() -> ApiException.notFound("Comanda no encontrada"));
        }

        List<Invoice> invoices;
        if (cashShiftId != null && orderId != null) {
            List<Invoice> byOrder = invoiceRepository.findByOrderId(orderId);
            invoices = new ArrayList<>();
            for (Invoice invoice : byOrder) {
                if (invoice.getCashShift() != null && cashShiftId.equals(invoice.getCashShift().getId())) {
                    invoices.add(invoice);
                }
            }
        } else if (cashShiftId != null) {
            invoices = invoiceRepository.findByCashShiftId(cashShiftId);
        } else if (orderId != null) {
            invoices = invoiceRepository.findByOrderId(orderId);
        } else {
            invoices = invoiceRepository.findAllByOrderByEmissionDateDescIdDesc();
            if (cashier) {
                Set<Integer> ownShiftIds = new HashSet<>();
                for (CashShift shift : cashShiftRepository.findByUserId(authUserId)) {
                    ownShiftIds.add(shift.getId());
                }
                List<Invoice> own = new ArrayList<>();
                for (Invoice invoice : invoices) {
                    if (invoice.getCashShift() != null && ownShiftIds.contains(invoice.getCashShift().getId())) {
                        own.add(invoice);
                    }
                }
                invoices = own;
            }
        }
        invoices = sortedInvoices(invoices);
        Map<Integer, com.simesa.backend.model.VoidInvoice> voidByInvoice = voidInvoicesByInvoice(invoices);
        List<InvoiceResponse> responses = new ArrayList<>();
        for (Invoice invoice : invoices) {
            // Listado ligero: el detalle/pagos completos se obtienen con GET /{id}.
            responses.add(InvoiceResponse.from(invoice, List.of(), List.of(), voidByInvoice.get(invoice.getId())));
        }
        return responses;
    }

    /** Detalle de factura (404; 403 al cajero de otro turno; §4.5.2). */
    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Integer id, Integer authUserId, String role) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Factura no encontrada"));
        if ("cashier".equals(role)) {
            CashShift shift = invoice.getCashShift();
            if (shift == null || shift.getUser() == null || !shift.getUser().getId().equals(authUserId)) {
                throw ApiException.forbidden("Solo un administrador puede consultar facturas de otros turnos");
            }
        }
        List<InvoiceDetail> details = sortedById(invoiceDetailRepository.findByInvoiceId(id));
        List<Payment> payments = sortedById(paymentRepository.findByInvoiceId(id));
        com.simesa.backend.model.VoidInvoice voidInvoice = voidInvoiceRepository.findByInvoiceId(id)
                .stream()
                .findFirst()
                .orElse(null);
        return InvoiceResponse.from(invoice, details, payments, voidInvoice);
    }

    // -------------------------------------------------------------------------
    // Anulación (RF-35, §4.6) — exclusiva del Administrador
    // -------------------------------------------------------------------------

    /**
     * Anula una factura (RF-35): 404 → 409 si ya anulada → acción de inventario
     * ({@code REINTEGRATE}: devolución inversa de la deducción M4 §6.2 con la receta
     * vigente; {@code WASTE}: sin movimiento de stock, filas de auditoría
     * {@code Merma} escritas DIRECTAMENTE con {@code InventoryAdjustmentRepository.save},
     * prohibido {@code InventoryAdjustmentService}, patrón congelado M4 §4.4.4/§11.8) →
     * correlativo de nota {@code ANU-%06d} con serie propia y bloqueo pesimista (§11.16) →
     * {@code VoidInvoice} en la misma transacción. La comanda sigue {@code PAID}, la mesa
     * sigue {@code AVAILABLE} y el acta de un turno cerrado no se reescribe (§6.5).
     */
    @Transactional
    public InvoiceResponse voidInvoice(Integer invoiceId, VoidInvoiceRequest request,
                                       Integer userId, String role) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> ApiException.notFound("Factura no encontrada"));
        if (voidInvoiceRepository.existsByInvoiceId(invoiceId)) {
            throw ApiException.conflict("La factura ya está anulada");
        }
        User admin = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));
        List<InvoiceDetail> details = sortedById(invoiceDetailRepository.findByInvoiceId(invoiceId));

        // Mapa producto por nombre de snapshot (invoice_details no persiste la FK de producto;
        // la comanda sigue PAID y sus ítems conservan la referencia vigente).
        Map<String, Product> productsByName = new HashMap<>();
        if (invoice.getOrder() != null) {
            for (OrderItem item : orderItemRepository.findByOrderId(invoice.getOrder().getId())) {
                if (item.getProduct() != null && item.getProduct().getName() != null) {
                    productsByName.putIfAbsent(item.getProduct().getName(), item.getProduct());
                }
            }
        }

        for (InvoiceDetail detail : details) {
            Product product = detail.getProductName() != null
                    ? productsByName.get(detail.getProductName())
                    : null;
            if (product == null) {
                continue;
            }
            BigDecimal detailQuantity = BigDecimal.valueOf(detail.getQuantity());
            if (request.inventoryAction() == InventoryAction.REINTEGRATE) {
                // Devolución inversa de la deducción M4 (§6.2) con la receta VIGENTE (§11.12):
                // compuesto → supply.stockCurrent += recipe.quantity × detail.quantity;
                // simple → product.stockCurrent += detail.quantity.
                if (Boolean.TRUE.equals(product.getIsComposite())) {
                    for (Recipe recipe : recipeRepository.findByProductId(product.getId())) {
                        if (recipe.getQuantity() == null || recipe.getSupply() == null
                                || recipe.getQuantity().signum() <= 0) {
                            continue;
                        }
                        Supply supply = recipe.getSupply();
                        BigDecimal returned = recipe.getQuantity().multiply(detailQuantity);
                        supply.setStockCurrent(supply.getStockCurrent() == null
                                ? returned
                                : supply.getStockCurrent().add(returned));
                        supplyRepository.save(supply);
                    }
                } else {
                    BigDecimal returned = detailQuantity;
                    product.setStockCurrent(product.getStockCurrent() == null
                            ? returned
                            : product.getStockCurrent().add(returned));
                    productRepository.save(product);
                }
            } else if (request.inventoryAction() == InventoryAction.WASTE) {
                // Merma: SIN movimiento de stock; fila de auditoría pura SOLO por línea de
                // receta de detalles compuestos (§11.13). Escritura directa al repositorio.
                if (Boolean.TRUE.equals(product.getIsComposite())) {
                    for (Recipe recipe : recipeRepository.findByProductId(product.getId())) {
                        if (recipe.getQuantity() == null || recipe.getSupply() == null
                                || recipe.getQuantity().signum() <= 0) {
                            continue;
                        }
                        InventoryAdjustment adjustment = new InventoryAdjustment();
                        adjustment.setSupply(recipe.getSupply());
                        adjustment.setUser(admin);
                        adjustment.setAdjustmentType("negative");
                        adjustment.setQuantity(recipe.getQuantity().multiply(detailQuantity));
                        adjustment.setReason("Merma");
                        adjustment.setSyncStatus("SYNCED");
                        inventoryAdjustmentRepository.save(adjustment);
                    }
                }
            }
        }

        // Correlativo de la nota: serie PROPIA e independiente de FAC- (§11.16).
        String noteSequentialNumber = nextVoidSequentialNumber();
        com.simesa.backend.model.VoidInvoice voidInvoice = new com.simesa.backend.model.VoidInvoice();
        voidInvoice.setInvoice(invoice);
        voidInvoice.setUser(admin);
        voidInvoice.setReason(request.reason());
        voidInvoice.setInventoryAction(request.inventoryAction());
        voidInvoice.setSequentialNumber(noteSequentialNumber);
        voidInvoice.setSyncStatus("SYNCED");
        voidInvoiceRepository.save(voidInvoice);

        List<Payment> payments = sortedById(paymentRepository.findByInvoiceId(invoiceId));
        return InvoiceResponse.from(invoice, details, payments, voidInvoice);
    }

    // -------------------------------------------------------------------------
    // Helpers privados
    // -------------------------------------------------------------------------

    /** Fila única de configuración (404 si el seeder no corrió). */
    private SystemConfig requireConfig() {
        return systemConfigRepository.findById(1)
                .orElseThrow(() -> ApiException.notFound("Configuración del sistema no encontrada"));
    }

    /** Ítems no anulados de una comanda (para precuenta). */
    private List<OrderItem> activeItems(Integer orderId) {
        List<OrderItem> active = new ArrayList<>();
        for (OrderItem item : orderItemRepository.findByOrderId(orderId)) {
            if (item.getStatus() != ItemStatus.CANCELLED) {
                active.add(item);
            }
        }
        return active;
    }

    /** Σ additionalCost de los modificadores de un ítem (precio efectivo, §11.10). */
    private BigDecimal modifiersTotal(Integer orderItemId) {
        BigDecimal total = BigDecimal.ZERO;
        for (com.simesa.backend.model.ItemModifier modifier : itemModifierRepository.findByOrderItemId(orderItemId)) {
            total = total.add(modifier.getAdditionalCost() == null
                    ? BigDecimal.ZERO
                    : modifier.getAdditionalCost());
        }
        return money(total);
    }

    /** Correlativo FAC-%06d: máximo + 1 con bloqueo pesimista (§4.4.4 regla 1). */
    private String nextSequentialNumber() {
        List<Invoice> last = invoiceRepository.findTopByOrderBySequentialNumberDesc(PageRequest.of(0, 1));
        int next = last.isEmpty() ? 1 : parseSequential(last.get(0).getSequentialNumber()) + 1;
        return String.format("FAC-%06d", next);
    }

    /** Correlativo ANU-%06d de la serie propia de notas (§4.6 regla 5, §11.16). */
    private String nextVoidSequentialNumber() {
        List<com.simesa.backend.model.VoidInvoice> last =
                voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(PageRequest.of(0, 1));
        int next = last.isEmpty() ? 1 : parseSequential(last.get(0).getSequentialNumber()) + 1;
        return String.format(VOID_SERIES, next);
    }

    /** Parseo del correlativo previo (tolerante ante series legacy: reinicia en 1). */
    private int parseSequential(String sequentialNumber) {
        if (sequentialNumber == null || sequentialNumber.length() < 4) {
            return 0;
        }
        try {
            return Integer.parseInt(sequentialNumber.substring(sequentialNumber.indexOf('-') + 1));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    /** Resolución §11.7: request → comanda → "Consumidor final" / "-". */
    private String resolveClientName(String fromRequest, String fromOrder) {
        if (fromRequest != null && !fromRequest.isBlank()) {
            return fromRequest;
        }
        if (fromOrder != null && !fromOrder.isBlank()) {
            return fromOrder;
        }
        return "Consumidor final";
    }

    private String resolveClientTaxId(String fromRequest, String fromOrder) {
        if (fromRequest != null && !fromRequest.isBlank()) {
            return fromRequest;
        }
        if (fromOrder != null && !fromOrder.isBlank()) {
            return fromOrder;
        }
        return "-";
    }

    /** Ordenación por {@code emissionDate} DESC con desempate {@code id} DESC (§4.5.1). */
    private List<Invoice> sortedInvoices(List<Invoice> invoices) {
        List<Invoice> sorted = new ArrayList<>(invoices);
        sorted.sort(Comparator
                .comparing(Invoice::getEmissionDate, Comparator.nullsLast(Comparator.naturalOrder())).reversed()
                .thenComparing(Comparator.comparing(Invoice::getId, Comparator.nullsLast(Comparator.naturalOrder())).reversed()));
        return sorted;
    }

    private Map<Integer, com.simesa.backend.model.VoidInvoice> voidInvoicesByInvoice(List<Invoice> invoices) {
        if (invoices.isEmpty()) {
            return Map.of();
        }
        List<Integer> invoiceIds = new ArrayList<>();
        for (Invoice invoice : invoices) {
            invoiceIds.add(invoice.getId());
        }
        Map<Integer, com.simesa.backend.model.VoidInvoice> byInvoice = new HashMap<>();
        for (com.simesa.backend.model.VoidInvoice voidInvoice : voidInvoiceRepository.findByInvoiceIdIn(invoiceIds)) {
            if (voidInvoice.getInvoice() != null) {
                byInvoice.put(voidInvoice.getInvoice().getId(), voidInvoice);
            }
        }
        return byInvoice;
    }

    /** Ordenación genérica por {@code id} ASC (detalles y pagos). */
    private <T> List<T> sortedById(List<T> items) {
        List<T> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(this::idOf, Comparator.nullsLast(Comparator.naturalOrder())));
        return sorted;
    }

    private Integer idOf(Object entity) {
        if (entity instanceof InvoiceDetail detail) {
            return detail.getId();
        }
        if (entity instanceof Payment payment) {
            return payment.getId();
        }
        if (entity instanceof OrderItem item) {
            return item.getId();
        }
        return null;
    }

    /** Monto LCU con escala 2 HALF_UP; {@code null} ⇒ 0.00 (§11.25). */
    private BigDecimal money(BigDecimal value) {
        BigDecimal base = value == null ? BigDecimal.ZERO : value;
        return base.setScale(2, RoundingMode.HALF_UP);
    }

    /** Monto = base × porcentaje / 100 (IVA), escala 2 HALF_UP (§6.2 paso 2). */
    private BigDecimal percentageOf(BigDecimal base, BigDecimal percentage) {
        BigDecimal rate = percentage == null ? BigDecimal.ZERO : percentage;
        return base.multiply(rate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    /** Factor porcentaje/100 para el IGTF (§6.2 paso 5). */
    private BigDecimal percentageFactor(BigDecimal percentage) {
        BigDecimal rate = percentage == null ? BigDecimal.ZERO : percentage;
        return rate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
    }

    /** Equivalente FC informativo = monto LCU / tasa, 2 dec HALF_UP (§11.25). */
    private BigDecimal toFc(BigDecimal amountLcu, BigDecimal exchangeRate) {
        BigDecimal rate = exchangeRate == null ? BigDecimal.ONE : exchangeRate;
        return amountLcu.divide(rate, 2, RoundingMode.HALF_UP);
    }
}
