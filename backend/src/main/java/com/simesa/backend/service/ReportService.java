package com.simesa.backend.service;

import com.simesa.backend.dto.CashBalanceReportResponse;
import com.simesa.backend.dto.CashBalanceShiftRowResponse;
import com.simesa.backend.dto.CashBalanceTotalsResponse;
import com.simesa.backend.dto.CashShiftSummaryResponse;
import com.simesa.backend.dto.OperationsReportResponse;
import com.simesa.backend.dto.PaymentMethodBreakdownResponse;
import com.simesa.backend.dto.PurchasesTotalsResponse;
import com.simesa.backend.dto.SalesTotalsResponse;
import com.simesa.backend.dto.VoidsTotalsResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.VoidInvoice;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.InventoryAction;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.PaymentRepository;
import com.simesa.backend.repository.PurchaseInvoiceRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reportes operativos y balance de caja consolidado del Módulo 6 (RF-32, CH-M06-03;
 * {@code MODULO6_BACKEND_SPEC.md §§4.1-4.2}).
 * <p>
 * Solo lectura (RN-08): agrega en memoria los turnos y facturas existentes con filtros
 * combinables {@code from}/{@code to}/{@code userId}/{@code cashShiftId} aplicados como
 * predicados en servicio (§3.2, decisión congelada). Los montos se leen sellados de las
 * facturas (RN-02/RN-03/RN-07) y el resumen por turno es el mismo cálculo de M5
 * (§6.4/§6.5) vía {@link CashShiftSummaryCalculator}: nada se recalcula.
 */
@Service
public class ReportService {

    /** Formato ISO-8601 UTC de las marcas de tiempo de respuesta (§4.1). */
    private static final DateTimeFormatter UTC_TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final CashShiftRepository cashShiftRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final VoidInvoiceRepository voidInvoiceRepository;
    private final PurchaseInvoiceRepository purchaseInvoiceRepository;
    private final UserRepository userRepository;
    private final CashShiftSummaryCalculator cashShiftSummaryCalculator;

    public ReportService(CashShiftRepository cashShiftRepository,
                         InvoiceRepository invoiceRepository,
                         PaymentRepository paymentRepository,
                         VoidInvoiceRepository voidInvoiceRepository,
                         PurchaseInvoiceRepository purchaseInvoiceRepository,
                         UserRepository userRepository,
                         CashShiftSummaryCalculator cashShiftSummaryCalculator) {
        this.cashShiftRepository = cashShiftRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.voidInvoiceRepository = voidInvoiceRepository;
        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
        this.userRepository = userRepository;
        this.cashShiftSummaryCalculator = cashShiftSummaryCalculator;
    }

    /**
     * Balance de caja consolidado (RF-32, §4.1): filas por turno (orden openedAt ASC,
     * desempate id ASC) con el resumen de M5 y totales consolidados = Σ filas.
     * {@code finalCountedCashLcu} y {@code differenceLcu} solo consolidan turnos CLOSED.
     */
    @Transactional(readOnly = true)
    public CashBalanceReportResponse getCashBalanceReport(LocalDate from, LocalDate to,
                                                          Integer userId, Integer cashShiftId) {
        validateFilters(from, to, userId, cashShiftId);

        Instant fromInstant = startOfDay(from);
        Instant toInstant = endOfDay(to);
        List<CashShift> inScope = new ArrayList<>();
        for (CashShift shift : cashShiftRepository.findAllByOrderByOpenedAtDesc()) {
            if (shift.getOpenedAt() == null) {
                continue;
            }
            Instant openedAt = shift.getOpenedAt().toInstant();
            if (fromInstant != null && openedAt.isBefore(fromInstant)) {
                continue;
            }
            if (toInstant != null && openedAt.isAfter(toInstant)) {
                continue;
            }
            if (userId != null && (shift.getUser() == null || !userId.equals(shift.getUser().getId()))) {
                continue;
            }
            if (cashShiftId != null && !cashShiftId.equals(shift.getId())) {
                continue;
            }
            inScope.add(shift);
        }
        inScope.sort(Comparator
                .comparing((CashShift shift) -> shift.getOpenedAt().toInstant())
                .thenComparing(CashShift::getId));

        long invoicesCount = 0;
        long voidedInvoicesCount = 0;
        BigDecimal subtotalLcu = BigDecimal.ZERO;
        BigDecimal taxLcu = BigDecimal.ZERO;
        BigDecimal igtfLcu = BigDecimal.ZERO;
        BigDecimal salesLcu = BigDecimal.ZERO;
        BigDecimal cashPaidLcu = BigDecimal.ZERO;
        BigDecimal cashPaidFc = BigDecimal.ZERO;
        BigDecimal changeGivenLcu = BigDecimal.ZERO;
        BigDecimal changeGivenFc = BigDecimal.ZERO;
        BigDecimal electronicLcu = BigDecimal.ZERO;
        BigDecimal expectedCashLcu = BigDecimal.ZERO;
        BigDecimal expectedCashFc = BigDecimal.ZERO;
        BigDecimal finalCountedCashLcu = null;
        BigDecimal differenceLcu = null;
        List<CashBalanceShiftRowResponse> rows = new ArrayList<>();

        for (CashShift shift : inScope) {
            CashShiftSummaryResponse summary = cashShiftSummaryCalculator.buildSummary(shift);
            // Subtotal e IVA no están en el summary de M5: se leen sellados de las facturas
            // no anuladas del turno (RN-02/RN-03/RN-07, §3.3). Una sola consulta por turno,
            // reutilizada por la detección de anuladas (guard de auditoría, 27-11-2026).
            List<Invoice> shiftInvoices = invoiceRepository.findByCashShiftId(shift.getId());
            Set<Integer> voidedIds = voidedInvoiceIds(shiftInvoices);
            for (Invoice invoice : shiftInvoices) {
                if (voidedIds.contains(invoice.getId())) {
                    continue;
                }
                subtotalLcu = subtotalLcu.add(money(invoice.getSubtotal()));
                taxLcu = taxLcu.add(money(invoice.getTaxAmount()));
            }
            invoicesCount += summary.invoicesCount() == null ? 0 : summary.invoicesCount();
            voidedInvoicesCount += summary.voidedInvoicesCount() == null ? 0 : summary.voidedInvoicesCount();
            igtfLcu = igtfLcu.add(money(summary.igtfCollectedLcu()));
            salesLcu = salesLcu.add(money(summary.totalInvoicedLcu()));
            cashPaidLcu = cashPaidLcu.add(money(summary.cashPaidLcu()));
            cashPaidFc = cashPaidFc.add(money(summary.cashPaidFc()));
            changeGivenLcu = changeGivenLcu.add(money(summary.changeGivenLcu()));
            changeGivenFc = changeGivenFc.add(money(summary.changeGivenFc()));
            electronicLcu = electronicLcu.add(money(summary.electronicTotalLcu()));
            expectedCashLcu = expectedCashLcu.add(money(summary.expectedCashLcu()));
            expectedCashFc = expectedCashFc.add(money(summary.expectedCashFc()));
            if (shift.getStatus() == CashShiftStatus.CLOSED && shift.getFinalCountedCash() != null) {
                // Un turno OPEN no tiene acta: el contado/diferencia solo consolidan CLOSED (§4.1).
                BigDecimal counted = money(shift.getFinalCountedCash());
                if (finalCountedCashLcu == null) {
                    finalCountedCashLcu = BigDecimal.ZERO;
                    differenceLcu = BigDecimal.ZERO;
                }
                finalCountedCashLcu = finalCountedCashLcu.add(counted);
                differenceLcu = differenceLcu.add(counted.subtract(money(summary.expectedCashLcu())));
            }
            rows.add(new CashBalanceShiftRowResponse(
                    shift.getId(),
                    shift.getUser() != null ? shift.getUser().getId() : null,
                    shift.getUser() != null ? shift.getUser().getFullName() : null,
                    formatUtc(shift.getOpenedAt()),
                    formatUtc(shift.getClosedAt()),
                    shift.getStatus() != null ? shift.getStatus().getCode() : null,
                    shift.getStatus() != null ? shift.getStatus().getLabel() : null,
                    money(shift.getInitialCashLcu()),
                    money(shift.getInitialCashFc()),
                    summary));
        }

        return new CashBalanceReportResponse(
                from != null ? from.toString() : null,
                to != null ? to.toString() : null,
                userId,
                cashShiftId,
                rows.size(),
                new CashBalanceTotalsResponse(
                        invoicesCount,
                        voidedInvoicesCount,
                        subtotalLcu,
                        taxLcu,
                        igtfLcu,
                        salesLcu,
                        cashPaidLcu,
                        cashPaidFc,
                        changeGivenLcu,
                        changeGivenFc,
                        electronicLcu,
                        expectedCashLcu,
                        expectedCashFc,
                        finalCountedCashLcu,
                        differenceLcu),
                rows);
    }

    /**
     * Reporte operativo consolidado (RF-32, §4.2): ventas (sin anuladas), anulaciones,
     * pagos por método (orden del catálogo M5 §3.1) y compras. Fecha de corte de ventas:
     * {@code emission_date}; compras: solo rango de fechas (§11.7).
     */
    @Transactional(readOnly = true)
    public OperationsReportResponse getOperationsReport(LocalDate from, LocalDate to,
                                                        Integer userId, Integer cashShiftId) {
        validateFilters(from, to, userId, cashShiftId);

        // Alcance de facturas: emission_date en el rango + cajero + turno (§4.2).
        Instant fromInstant = startOfDay(from);
        Instant toInstant = endOfDay(to);
        List<Invoice> scope = new ArrayList<>();
        for (Invoice invoice : invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()) {
            Instant emission = invoice.getEmissionDate() == null ? null : invoice.getEmissionDate().toInstant();
            if (fromInstant != null && (emission == null || emission.isBefore(fromInstant))) {
                continue;
            }
            if (toInstant != null && (emission == null || emission.isAfter(toInstant))) {
                continue;
            }
            if (userId != null && (invoice.getCashShift() == null || invoice.getCashShift().getUser() == null
                    || !userId.equals(invoice.getCashShift().getUser().getId()))) {
                continue;
            }
            if (cashShiftId != null && (invoice.getCashShift() == null
                    || !cashShiftId.equals(invoice.getCashShift().getId()))) {
                continue;
            }
            scope.add(invoice);
        }
        scope.sort(Comparator
                .comparing((Invoice invoice) -> invoice.getEmissionDate() == null
                        ? Instant.EPOCH
                        : invoice.getEmissionDate().toInstant())
                .thenComparing(Invoice::getId));

        Map<Integer, VoidInvoice> notesByInvoice = new HashMap<>();
        if (!scope.isEmpty()) {
            List<Integer> scopeIds = new ArrayList<>();
            for (Invoice invoice : scope) {
                scopeIds.add(invoice.getId());
            }
            for (VoidInvoice note : voidInvoiceRepository.findByInvoiceIdIn(scopeIds)) {
                if (note.getInvoice() != null) {
                    notesByInvoice.put(note.getInvoice().getId(), note);
                }
            }
        }

        long salesCount = 0;
        long voidedCount = 0;
        long reintegratedCount = 0;
        long wasteCount = 0;
        BigDecimal subtotalLcu = BigDecimal.ZERO;
        BigDecimal taxLcu = BigDecimal.ZERO;
        BigDecimal igtfLcu = BigDecimal.ZERO;
        BigDecimal totalLcu = BigDecimal.ZERO;
        BigDecimal voidedTotalLcu = BigDecimal.ZERO;
        Map<PaymentMethod, Long> transactionsByMethod = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, BigDecimal> paidLcuByMethod = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, BigDecimal> paidFcByMethod = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, BigDecimal> changeLcuByMethod = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, BigDecimal> changeFcByMethod = new EnumMap<>(PaymentMethod.class);

        for (Invoice invoice : scope) {
            if (notesByInvoice.containsKey(invoice.getId())) {
                // Factura anulada: visible en voids, excluida de sales y pagos (M5 §6.5).
                voidedCount++;
                voidedTotalLcu = voidedTotalLcu.add(money(invoice.getTotalAmount()));
                VoidInvoice note = notesByInvoice.get(invoice.getId());
                if (note != null && note.getInventoryAction() == InventoryAction.REINTEGRATE) {
                    reintegratedCount++;
                }
                if (note != null && note.getInventoryAction() == InventoryAction.WASTE) {
                    wasteCount++;
                }
                continue;
            }
            salesCount++;
            subtotalLcu = subtotalLcu.add(money(invoice.getSubtotal()));
            taxLcu = taxLcu.add(money(invoice.getTaxAmount()));
            igtfLcu = igtfLcu.add(money(invoice.getIgtfAmount()));
            totalLcu = totalLcu.add(money(invoice.getTotalAmount()));
            for (Payment payment : paymentRepository.findByInvoiceId(invoice.getId())) {
                PaymentMethod method = payment.getPaymentMethod();
                if (method == null) {
                    continue;
                }
                transactionsByMethod.merge(method, 1L, Long::sum);
                paidLcuByMethod.merge(method, money(payment.getAmountPaidLcu()), BigDecimal::add);
                paidFcByMethod.merge(method, money(payment.getAmountPaidFc()), BigDecimal::add);
                changeLcuByMethod.merge(method, money(payment.getChangeGivenLcu()), BigDecimal::add);
                changeFcByMethod.merge(method, money(payment.getChangeGivenFc()), BigDecimal::add);
            }
        }

        // Una fila por método con al menos una transacción, en el orden fijo del catálogo (§4.2).
        List<PaymentMethodBreakdownResponse> paymentsByMethod = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            Long transactions = transactionsByMethod.get(method);
            if (transactions == null) {
                continue;
            }
            paymentsByMethod.add(new PaymentMethodBreakdownResponse(
                    method.getCode(),
                    method.getLabel(),
                    transactions,
                    money(paidLcuByMethod.getOrDefault(method, BigDecimal.ZERO)),
                    money(paidFcByMethod.getOrDefault(method, BigDecimal.ZERO)),
                    money(changeLcuByMethod.getOrDefault(method, BigDecimal.ZERO)),
                    money(changeFcByMethod.getOrDefault(method, BigDecimal.ZERO))));
        }

        // Compras: solo rango de fechas sobre emission_date (LocalDate); el cajero y el
        // turno no aplican (§11.7).
        long purchasesCount = 0;
        BigDecimal purchasesTotal = BigDecimal.ZERO;
        for (PurchaseInvoice purchase : purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc()) {
            LocalDate emission = purchase.getEmissionDate();
            if (emission == null) {
                continue;
            }
            if (from != null && emission.isBefore(from)) {
                continue;
            }
            if (to != null && emission.isAfter(to)) {
                continue;
            }
            purchasesCount++;
            purchasesTotal = purchasesTotal.add(money(purchase.getTotalAmount()));
        }

        return new OperationsReportResponse(
                from != null ? from.toString() : null,
                to != null ? to.toString() : null,
                userId,
                cashShiftId,
                new SalesTotalsResponse(salesCount, subtotalLcu, taxLcu, igtfLcu, totalLcu),
                new VoidsTotalsResponse(voidedCount, voidedTotalLcu, reintegratedCount, wasteCount),
                paymentsByMethod,
                new PurchasesTotalsResponse(purchasesCount, purchasesTotal));
    }

    // -------------------------------------------------------------------------
    // Validaciones y ayudantes compartidos (§4.1 / §4.5)
    // -------------------------------------------------------------------------

    /** Validaciones en orden (primera falla gana): rango 400, turno 404, cajero 404. */
    private void validateFilters(LocalDate from, LocalDate to, Integer userId, Integer cashShiftId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("El rango de fechas no es válido");
        }
        if (cashShiftId != null && !cashShiftRepository.existsById(cashShiftId)) {
            throw ApiException.notFound("Turno de caja no encontrado");
        }
        if (userId != null && !userRepository.existsById(userId)) {
            throw ApiException.notFound("Usuario no encontrado");
        }
    }

    /** Ids de facturas anuladas (exclusión M5 §6.5 aplicada a los montos sellados). */
    private Set<Integer> voidedInvoiceIds(List<Invoice> invoices) {
        if (invoices.isEmpty()) {
            return Set.of();
        }
        List<Integer> invoiceIds = new ArrayList<>();
        for (Invoice invoice : invoices) {
            invoiceIds.add(invoice.getId());
        }
        Set<Integer> voidedIds = new HashSet<>();
        for (VoidInvoice note : voidInvoiceRepository.findByInvoiceIdIn(invoiceIds)) {
            if (note.getInvoice() != null) {
                voidedIds.add(note.getInvoice().getId());
            }
        }
        return voidedIds;
    }

    /** Límite inferior inclusivo: {@code from T00:00:00Z} (§4.1). */
    private Instant startOfDay(LocalDate from) {
        return from != null ? from.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
    }

    /** Límite superior inclusivo: {@code to T23:59:59.999999999Z} (§4.1). */
    private Instant endOfDay(LocalDate to) {
        return to != null ? to.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC).toInstant() : null;
    }

    /** Marca de tiempo ISO-8601 UTC para la respuesta; {@code null} se conserva. */
    private String formatUtc(java.time.OffsetDateTime timestamp) {
        return timestamp == null ? null : UTC_TIMESTAMP.format(timestamp.toInstant());
    }

    /** Normaliza montos a escala 2 HALF_UP; {@code null} ⇒ 0.00 (igual M5 §11.25). */
    private BigDecimal money(BigDecimal value) {
        BigDecimal base = value == null ? BigDecimal.ZERO : value;
        return base.setScale(2, RoundingMode.HALF_UP);
    }
}