package com.simesa.backend.service;

import com.simesa.backend.dto.CashShiftCloseRequest;
import com.simesa.backend.dto.CashShiftCloseResponse;
import com.simesa.backend.dto.CashShiftOpenRequest;
import com.simesa.backend.dto.CashShiftResponse;
import com.simesa.backend.dto.CashShiftSummaryResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.PaymentRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Gesti�n de turnos de caja: apertura (RN-08, un turno OPEN por cajero con bloqueo
 * pesimista de la fila de {@code users}), listado con filtro impl�cito por rol,
 * consulta del turno activo y cierre con arqueo (RF-34).
 * <p>
 * Trazabilidad: {@code MODULO5_BACKEND_SPEC.md §§4.2, §6.4, §6.5}.
 */
@Service
public class CashShiftService {

    private final CashShiftRepository cashShiftRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final VoidInvoiceRepository voidInvoiceRepository;
    private final UserRepository userRepository;

    public CashShiftService(CashShiftRepository cashShiftRepository,
                            InvoiceRepository invoiceRepository,
                            PaymentRepository paymentRepository,
                            VoidInvoiceRepository voidInvoiceRepository,
                            UserRepository userRepository) {
        this.cashShiftRepository = cashShiftRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.voidInvoiceRepository = voidInvoiceRepository;
        this.userRepository = userRepository;
    }

    /**
     * Abre un turno de caja (RF-34, RN-08): {@code user_id} SIEMPRE del usuario
     * autenticado (nunca del body); {@code opened_at} UTC sellado por el servidor;
     * fondos por defecto {@code 0.00}.
     * <p>
     * RN-08 se garantiza bloqueando pesimistamente la fila de {@code users} y verificando
     * {@code existsByUserIdAndStatus(OPEN)} dentro de la misma transacci�n (patr�n RN-06
     * de M3 §11.5: H2 no soporta �ndices �nicos parciales y el despliegue es una �nica
     * instancia LAN).
     */
    @Transactional
    public CashShiftResponse openCashShift(CashShiftOpenRequest request, Integer userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));
        if (cashShiftRepository.existsByUserIdAndStatus(userId, CashShiftStatus.OPEN)) {
            throw ApiException.conflict("Ya tiene un turno de caja abierto");
        }
        CashShift shift = new CashShift();
        shift.setUser(user);
        shift.setOpenedAt(OffsetDateTime.now(ZoneOffset.UTC));
        shift.setInitialCashLcu(money(request != null ? request.initialCashLcu() : null));
        shift.setInitialCashFc(money(request != null ? request.initialCashFc() : null));
        shift.setStatus(CashShiftStatus.OPEN);
        shift.setSyncStatus("SYNCED");
        return CashShiftResponse.from(cashShiftRepository.save(shift));
    }

    /**
     * Lista turnos con filtros combinables ({@code userId}, {@code status}), orden
     * {@code openedAt} DESC con desempate {@code id} DESC.
     * <p>
     * Filtro impl�cito (§4.2.2): el cajero consulta SOLO sus propios turnos; si env�a
     * un {@code userId} ajeno responde 403. {@code admin} ve todo. Las respuestas del
     * listado no incluyen el bloque {@code summary} (solo {@code /active}, {@code /{id}}
     * y el cierre lo exponen); los turnos cerrados s� exponen los valores derivados del
     * acta (esperado/diferencia) recalculados con la f�rmula §6.4.
     */
    @Transactional(readOnly = true)
    public List<CashShiftResponse> getCashShifts(Integer authUserId, String role,
                                                 Integer filterUserId, CashShiftStatus status) {
        Integer effectiveUserId = filterUserId;
        if ("cashier".equals(role)) {
            if (filterUserId != null && !filterUserId.equals(authUserId)) {
                throw ApiException.forbidden("Solo un administrador puede consultar turnos de otros cajeros");
            }
            effectiveUserId = authUserId;
        }
        List<CashShift> shifts;
        if (effectiveUserId != null && status != null) {
            shifts = cashShiftRepository.findByUserIdAndStatus(effectiveUserId, status);
        } else if (effectiveUserId != null) {
            shifts = cashShiftRepository.findByUserId(effectiveUserId);
        } else if (status != null) {
            shifts = cashShiftRepository.findByStatus(status);
        } else {
            shifts = cashShiftRepository.findAllByOrderByOpenedAtDesc();
        }
        List<CashShift> sorted = new ArrayList<>(shifts);
        sorted.sort(Comparator
                .comparing(CashShift::getOpenedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed()
                .thenComparing(Comparator.comparing(CashShift::getId, Comparator.nullsLast(Comparator.naturalOrder())).reversed()));
        List<CashShiftResponse> responses = new ArrayList<>();
        for (CashShift shift : sorted) {
            responses.add(toResponse(shift, false));
        }
        return responses;
    }

    /** Turno {@code OPEN} del usuario autenticado (404 si no lo tiene; §4.2.3). */
    @Transactional(readOnly = true)
    public CashShiftResponse getActiveCashShift(Integer userId) {
        List<CashShift> found = cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(userId, CashShiftStatus.OPEN);
        if (found.isEmpty()) {
            throw ApiException.notFound("No tiene un turno de caja abierto");
        }
        return toResponse(found.get(0), true);
    }

    /** Detalle de turno con resumen de cobros (404 si no existe; 403 al cajero ajeno; §4.2.4). */
    @Transactional(readOnly = true)
    public CashShiftResponse getCashShift(Integer id, Integer authUserId, String role) {
        CashShift shift = cashShiftRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Turno de caja no encontrado"));
        assertVisibleByCashier(shift, authUserId, role,
                "Solo un administrador puede consultar turnos de otros cajeros");
        return toResponse(shift, true);
    }

    /**
     * Cierre con arqueo (RF-34, §6.4): sella {@code finalCountedCash} (contado en Bs),
     * {@code closed_at} UTC y {@code status = CLOSED}; calcula el esperado en LCU y FC
     * (SIEMPRE excluyendo facturas anuladas, §6.5) y la diferencia con etiqueta
     * Sobrante/Faltante/Cuadrado. El acta es inmutable: re-cierre ⇒ 409 sin re-arqueo.
     */
    @Transactional
    public CashShiftCloseResponse closeCashShift(Integer id, CashShiftCloseRequest request,
                                                 Integer authUserId, String role) {
        CashShift shift = cashShiftRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("Turno de caja no encontrado"));
        assertVisibleByCashier(shift, authUserId, role,
                "Solo el cajero del turno o un administrador pueden cerrarlo");
        if (shift.getStatus() == CashShiftStatus.CLOSED) {
            throw ApiException.conflict("El turno de caja ya está cerrado");
        }
        CashShiftSummaryResponse summary = buildSummary(shift);
        shift.setFinalCountedCash(money(request.finalCountedCash()));
        shift.setClosedAt(OffsetDateTime.now(ZoneOffset.UTC));
        shift.setStatus(CashShiftStatus.CLOSED);
        shift.setSyncStatus("SYNCED");
        CashShift saved = cashShiftRepository.save(shift);
        CashShiftResponse response = CashShiftResponse.from(saved, summary,
                summary.expectedCashLcu(), summary.expectedCashFc());
        return CashShiftCloseResponse.of(response);
    }

    // -------------------------------------------------------------------------
    // Resumen de cobros y f�rmula de arqueo (§6.4 / §6.5)
    // -------------------------------------------------------------------------

    /**
     * Resumen de cobros del turno sobre facturas NO anuladas (reversi�n de ingresos por
     * consulta, §6.5) + valores esperados del arqueo:
     * <pre>
     * expectedCashLcu = initialCashLcu + Σ(CASH_LCU.amountPaidLcu) − Σ(changeGivenLcu) + Σ(invoices.igtfAmount)
     * expectedCashFc  = initialCashFc  + Σ(CASH_FC.amountPaidFc)  − Σ(changeGivenFc)
     * </pre>
     */
    private CashShiftSummaryResponse buildSummary(CashShift shift) {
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

    /** Respuesta con resumen (detalle/activo/cierre) o solo con el acta derivada (listado). */
    private CashShiftResponse toResponse(CashShift shift, boolean includeSummary) {
        CashShiftSummaryResponse summary = null;
        BigDecimal expectedCashLcu = null;
        BigDecimal expectedCashFc = null;
        if (includeSummary || shift.getStatus() == CashShiftStatus.CLOSED) {
            CashShiftSummaryResponse computed = buildSummary(shift);
            expectedCashLcu = computed.expectedCashLcu();
            expectedCashFc = computed.expectedCashFc();
            if (includeSummary) {
                summary = computed;
            }
        }
        return CashShiftResponse.from(shift, summary, expectedCashLcu, expectedCashFc);
    }

    /** Ids de facturas anuladas del turno (exclusi�n por consulta, §6.5). */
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

    /** Visibilidad del cajero sobre un turno ajeno (403 con el literal correspondiente). */
    private void assertVisibleByCashier(CashShift shift, Integer authUserId, String role, String message) {
        if ("cashier".equals(role)
                && (shift.getUser() == null || !shift.getUser().getId().equals(authUserId))) {
            throw ApiException.forbidden(message);
        }
    }

    /** Normaliza montos a escala 2 HALF_UP; {@code null} ⇒ 0.00 (§11.25). */
    private BigDecimal money(BigDecimal value) {
        BigDecimal base = value == null ? BigDecimal.ZERO : value;
        return base.setScale(2, RoundingMode.HALF_UP);
    }
}
