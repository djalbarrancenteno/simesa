package com.simesa.backend.service;

import com.simesa.backend.dto.CashShiftSummaryResponse;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.PaymentRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cálculo compartido del resumen de cobros de un turno de caja: la fórmula congelada
 * de arqueo del Módulo 5 (§6.4) sobre facturas NO anuladas (reversión de ingresos por
 * consulta, §6.5).
 * <p>
 * Se extrae de {@code CashShiftService} para su <b>reutilización obligatoria</b> en los
 * reportes del Módulo 6 (RF-32, {@code MODULO6_BACKEND_SPEC.md §4.1}) <b>sin cambiar el
 * comportamiento ni las respuestas de M5</b>: {@code CashShiftService} delega aquí con
 * los mismos repositorios, de modo que las 391 pruebas previas permanecen en verde.
 * <pre>
 * expectedCashLcu = initialCashLcu + Σ(CASH_LCU.amountPaidLcu) − Σ(changeGivenLcu) + Σ(invoices.igtfAmount)
 * expectedCashFc  = initialCashFc  + Σ(CASH_FC.amountPaidFc)  − Σ(changeGivenFc)
 * </pre>
 */
@Component
public class CashShiftSummaryCalculator {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final VoidInvoiceRepository voidInvoiceRepository;

    public CashShiftSummaryCalculator(InvoiceRepository invoiceRepository,
                                      PaymentRepository paymentRepository,
                                      VoidInvoiceRepository voidInvoiceRepository) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.voidInvoiceRepository = voidInvoiceRepository;
    }

    /**
     * Resumen de cobros del turno sobre facturas NO anuladas (§6.5) + valores esperados
     * del arqueo (§6.4). Mismo cálculo y mismos montos que el método privado de M5.
     */
    public CashShiftSummaryResponse buildSummary(CashShift shift) {
        List<Invoice> invoices = invoiceRepository.findByCashShiftId(shift.getId());
        Set<Integer> voidedIds = voidedInvoiceIds(invoices);

        long invoicesCount = 0;
        BigDecimal totalInvoicedLcu = BigDecimal.ZERO;
        BigDecimal cashPaidLcu = BigDecimal.ZERO;
        BigDecimal cashPaidFc = BigDecimal.ZERO;
        BigDecimal changeGivenLcu = BigDecimal.ZERO;
        BigDecimal changeGivenFc = BigDecimal.ZERO;
        BigDecimal igtfCollectedLcu = BigDecimal.ZERO;
        BigDecimal electronicTotalLcu = BigDecimal.ZERO;
        BigDecimal expectedCashLcu = money(shift.getInitialCashLcu());
        BigDecimal expectedCashFc = money(shift.getInitialCashFc());

        for (Invoice invoice : invoices) {
            if (voidedIds.contains(invoice.getId())) {
                // Factura anulada: no aporta pagos ni IGTF al esperado (§6.5).
                continue;
            }
            invoicesCount++;
            totalInvoicedLcu = totalInvoicedLcu.add(money(invoice.getTotalAmount()));
            igtfCollectedLcu = igtfCollectedLcu.add(money(invoice.getIgtfAmount()));
            expectedCashLcu = expectedCashLcu.add(money(invoice.getIgtfAmount()));
            for (Payment payment : paymentRepository.findByInvoiceId(invoice.getId())) {
                if (payment.getPaymentMethod() == PaymentMethod.CASH_LCU) {
                    cashPaidLcu = cashPaidLcu.add(money(payment.getAmountPaidLcu()));
                    expectedCashLcu = expectedCashLcu.add(money(payment.getAmountPaidLcu()));
                }
                if (payment.getPaymentMethod() == PaymentMethod.CASH_FC) {
                    cashPaidFc = cashPaidFc.add(money(payment.getAmountPaidFc()));
                    expectedCashFc = expectedCashFc.add(money(payment.getAmountPaidFc()));
                }
                if (isElectronic(payment.getPaymentMethod())) {
                    electronicTotalLcu = electronicTotalLcu.add(money(payment.getAmountPaidLcu()));
                }
                changeGivenLcu = changeGivenLcu.add(money(payment.getChangeGivenLcu()));
                changeGivenFc = changeGivenFc.add(money(payment.getChangeGivenFc()));
                expectedCashLcu = expectedCashLcu.subtract(money(payment.getChangeGivenLcu()));
                expectedCashFc = expectedCashFc.subtract(money(payment.getChangeGivenFc()));
            }
        }
        return new CashShiftSummaryResponse(
                invoicesCount,
                (long) voidedIds.size(),
                money(totalInvoicedLcu),
                money(cashPaidLcu),
                money(cashPaidFc),
                money(changeGivenLcu),
                money(changeGivenFc),
                money(igtfCollectedLcu),
                money(electronicTotalLcu),
                money(expectedCashLcu),
                money(expectedCashFc));
    }

    /** Ids de facturas anuladas del turno (exclusión por consulta, §6.5). */
    private Set<Integer> voidedInvoiceIds(List<Invoice> invoices) {
        if (invoices.isEmpty()) {
            return Set.of();
        }
        List<Integer> invoiceIds = new ArrayList<>();
        for (Invoice invoice : invoices) {
            invoiceIds.add(invoice.getId());
        }
        Set<Integer> voidedIds = new HashSet<>();
        for (com.simesa.backend.model.VoidInvoice voidInvoice : voidInvoiceRepository.findByInvoiceIdIn(invoiceIds)) {
            if (voidInvoice.getInvoice() != null) {
                voidedIds.add(voidInvoice.getInvoice().getId());
            }
        }
        return voidedIds;
    }

    private boolean isElectronic(PaymentMethod method) {
        return method == PaymentMethod.DEBIT_CARD
                || method == PaymentMethod.CREDIT_CARD
                || method == PaymentMethod.TRANSFER
                || method == PaymentMethod.MOBILE_PAYMENT;
    }

    /** Normaliza montos a escala 2 HALF_UP; {@code null} ⇒ 0.00 (M5 §11.25). */
    private BigDecimal money(BigDecimal value) {
        BigDecimal base = value == null ? BigDecimal.ZERO : value;
        return base.setScale(2, RoundingMode.HALF_UP);
    }
}