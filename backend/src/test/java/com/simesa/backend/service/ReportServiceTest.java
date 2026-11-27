package com.simesa.backend.service;

import com.simesa.backend.dto.CashBalanceReportResponse;
import com.simesa.backend.dto.CashShiftSummaryResponse;
import com.simesa.backend.dto.OperationsReportResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ReportService (§9.1, REP-01..REP-12), Mockito puro sin
 * contexto Spring. REP-01 y REP-12 reproducen los ejemplos numéricos de los §4.1/§4.2
 * (mismo turno del ejemplo M5 §6.3). El resumen por turno es el cálculo compartido de
 * M5 (CashShiftSummaryCalculator) y las pruebas lo ejercitan vía mock con los valores
 * del ejemplo.
 */
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private VoidInvoiceRepository voidInvoiceRepository;

    @Mock
    private PurchaseInvoiceRepository purchaseInvoiceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CashShiftSummaryCalculator cashShiftSummaryCalculator;

    @InjectMocks
    private ReportService reportService;

    private User cashier(Integer id, String fullName) {
        User user = new User();
        user.setId(id);
        user.setFullName(fullName);
        user.setRole(new Role("cashier", "Cajero"));
        return user;
    }

    private CashShift shift(Integer id, User user, String openedAt, String closedAt,
                            String initialLcu, String initialFc, String finalCounted) {
        CashShift shift = new CashShift();
        shift.setId(id);
        shift.setUser(user);
        shift.setOpenedAt(OffsetDateTime.ofInstant(java.time.Instant.parse(openedAt), ZoneOffset.UTC));
        if (closedAt != null) {
            shift.setClosedAt(OffsetDateTime.ofInstant(java.time.Instant.parse(closedAt), ZoneOffset.UTC));
        }
        shift.setInitialCashLcu(new BigDecimal(initialLcu));
        shift.setInitialCashFc(new BigDecimal(initialFc));
        if (finalCounted != null) {
            shift.setFinalCountedCash(new BigDecimal(finalCounted));
        }
        shift.setStatus(closedAt == null ? CashShiftStatus.OPEN : CashShiftStatus.CLOSED);
        return shift;
    }

    private Invoice invoice(Integer id, CashShift shift, String emissionAt, String subtotal,
                            String tax, String igtf, String total) {
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setCashShift(shift);
        invoice.setSequentialNumber("FAC-%06d".formatted(id));
        invoice.setEmissionDate(OffsetDateTime.ofInstant(java.time.Instant.parse(emissionAt), ZoneOffset.UTC));
        invoice.setSubtotal(new BigDecimal(subtotal));
        invoice.setTaxAmount(new BigDecimal(tax));
        invoice.setIgtfAmount(new BigDecimal(igtf));
        invoice.setTotalAmount(new BigDecimal(total));
        invoice.setExchangeRate(new BigDecimal("36.0000"));
        invoice.setClientName("Consumidor final");
        invoice.setClientTaxId("-");
        return invoice;
    }

    private Payment payment(Integer id, PaymentMethod method, String lcu, String fc,
                            String changeLcu, String changeFc) {
        Payment payment = new Payment();
        payment.setId(id);
        payment.setPaymentMethod(method);
        payment.setAmountPaidLcu(new BigDecimal(lcu));
        payment.setAmountPaidFc(new BigDecimal(fc));
        payment.setChangeGivenLcu(new BigDecimal(changeLcu));
        payment.setChangeGivenFc(new BigDecimal(changeFc));
        return payment;
    }

    /** Resumen del ejemplo M5 §6.3 (una factura, cobro mixto, IGTF 10.80, vuelto 90.00). */
    private CashShiftSummaryResponse example63Summary() {
        return new CashShiftSummaryResponse(1L, 0L,
                new BigDecimal("730.00"), new BigDecimal("449.20"), new BigDecimal("10.00"),
                new BigDecimal("90.00"), new BigDecimal("0.00"), new BigDecimal("10.80"),
                new BigDecimal("0.00"), new BigDecimal("570.00"), new BigDecimal("15.00"));
    }

    private CashShiftSummaryResponse zeroSummary() {
        return new CashShiftSummaryResponse(0L, 0L, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO);
    }

    // ------------------------------------------------------------------
    // REP-01: balance del ejemplo §4.1
    // ------------------------------------------------------------------

    @Test
    @DisplayName("REP-01: balance del ejemplo §4.1 reproduce los totales exactos")
    void testRep01CashBalanceExample() {
        User cashier = cashier(2, "Cajero Principal");
        CashShift closed = shift(1, cashier, "2026-11-27T10:00:00Z", "2026-11-27T18:00:00Z",
                "200.00", "5.00", "569.00");
        Invoice example = invoice(100, closed, "2026-11-27T14:00:00Z",
                "620.00", "99.20", "10.80", "730.00");
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(closed));
        when(cashShiftSummaryCalculator.buildSummary(closed)).thenReturn(example63Summary());
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of(example));
        when(voidInvoiceRepository.findByInvoiceIdIn(List.of(100))).thenReturn(List.of());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, null);

        assertEquals(1, response.shiftsCount());
        assertEquals(1, response.totals().invoicesCount());
        assertEquals(0, response.totals().voidedInvoicesCount());
        assertEquals(0, new BigDecimal("620.00").compareTo(response.totals().subtotalLcu()));
        assertEquals(0, new BigDecimal("99.20").compareTo(response.totals().taxLcu()));
        assertEquals(0, new BigDecimal("10.80").compareTo(response.totals().igtfLcu()));
        assertEquals(0, new BigDecimal("730.00").compareTo(response.totals().salesLcu()));
        assertEquals(0, new BigDecimal("449.20").compareTo(response.totals().cashPaidLcu()));
        assertEquals(0, new BigDecimal("10.00").compareTo(response.totals().cashPaidFc()));
        assertEquals(0, new BigDecimal("90.00").compareTo(response.totals().changeGivenLcu()));
        assertEquals(0, new BigDecimal("0.00").compareTo(response.totals().changeGivenFc()));
        assertEquals(0, new BigDecimal("0.00").compareTo(response.totals().electronicLcu()));
        assertEquals(0, new BigDecimal("570.00").compareTo(response.totals().expectedCashLcu()));
        assertEquals(0, new BigDecimal("15.00").compareTo(response.totals().expectedCashFc()));
        assertEquals(0, new BigDecimal("569.00").compareTo(response.totals().finalCountedCashLcu()));
        assertEquals(0, new BigDecimal("-1.00").compareTo(response.totals().differenceLcu()));
        assertEquals("2026-11-27T10:00:00Z", response.shifts().get(0).openedAt());
        assertEquals("2026-11-27T18:00:00Z", response.shifts().get(0).closedAt());
        assertEquals("Cajero Principal", response.shifts().get(0).cashierName());
    }

    @Test
    @DisplayName("REP-02: la factura anulada no suma en sales/subtotal y el conteo de anuladas es visible")
    void testRep02VoidedInvoiceExcluded() {
        User cashier = cashier(2, "Cajero Principal");
        CashShift closed = shift(1, cashier, "2026-11-27T10:00:00Z", "2026-11-27T18:00:00Z",
                "0.00", "0.00", "800.00");
        Invoice valid = invoice(100, closed, "2026-11-27T14:00:00Z", "620.00", "99.20", "10.80", "730.00");
        Invoice voided = invoice(101, closed, "2026-11-27T15:00:00Z", "100.00", "16.00", "0.00", "116.00");
        VoidInvoice note = new VoidInvoice();
        note.setId(1);
        note.setInvoice(voided);
        note.setUser(cashier);
        note.setSequentialNumber("ANU-000001");
        note.setReason("Prueba");
        note.setInventoryAction(InventoryAction.REINTEGRATE);
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(closed));
        // Resumen M5 §6.5: solo la válida suma (730.00); la anulada solo cuenta en voided.
        when(cashShiftSummaryCalculator.buildSummary(closed)).thenReturn(new CashShiftSummaryResponse(
                1L, 1L, new BigDecimal("730.00"), ZERO, ZERO, ZERO, ZERO, new BigDecimal("10.80"),
                ZERO, new BigDecimal("740.80"), ZERO));
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of(valid, voided));
        when(voidInvoiceRepository.findByInvoiceIdIn(List.of(100, 101))).thenReturn(List.of(note));

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, null);

        assertEquals(0, new BigDecimal("620.00").compareTo(response.totals().subtotalLcu()));
        assertEquals(0, new BigDecimal("730.00").compareTo(response.totals().salesLcu()));
        assertEquals(0, new BigDecimal("10.80").compareTo(response.totals().igtfLcu()));
        assertEquals(1, response.totals().invoicesCount());
        assertEquals(1, response.totals().voidedInvoicesCount());
        assertEquals(0, new BigDecimal("800.00").compareTo(response.totals().finalCountedCashLcu()));
        assertEquals(0, new BigDecimal("59.20").compareTo(response.totals().differenceLcu()));
    }

    @Test
    @DisplayName("REP-03: filtro from/to incluye solo turnos con openedAt dentro del rango UTC")
    void testRep03DateFilter() {
        User cashier = cashier(2, "Cajero A");
        CashShift inside = shift(1, cashier, "2026-11-01T12:00:00Z", "2026-11-01T20:00:00Z", "0.00", "0.00", null);
        CashShift before = shift(2, cashier, "2026-10-31T23:00:00Z", "2026-11-01T01:00:00Z", "0.00", "0.00", null);
        CashShift after = shift(3, cashier, "2026-12-01T00:00:00Z", null, "0.00", "0.00", null);
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(after, inside, before));
        when(cashShiftSummaryCalculator.buildSummary(inside)).thenReturn(zeroSummary());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(
                LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"), null, null);

        assertEquals(1, response.shiftsCount());
        assertEquals(1, response.shifts().get(0).id());
        assertEquals("2026-11-01", response.from());
        assertEquals("2026-11-30", response.to());
    }

    @Test
    @DisplayName("REP-04: filtro userId incluye solo turnos del cajero indicado")
    void testRep04UserFilter() {
        User cashierA = cashier(2, "Cajero A");
        User cashierB = cashier(3, "Cajero B");
        CashShift shiftA = shift(1, cashierA, "2026-11-27T10:00:00Z", null, "0.00", "0.00", null);
        CashShift shiftB = shift(2, cashierB, "2026-11-27T11:00:00Z", null, "0.00", "0.00", null);
        when(userRepository.existsById(2)).thenReturn(true);
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(shiftB, shiftA));
        when(cashShiftSummaryCalculator.buildSummary(shiftA)).thenReturn(zeroSummary());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, 2, null);

        assertEquals(1, response.shiftsCount());
        assertEquals(1, response.shifts().get(0).id());
        assertEquals(2, response.shifts().get(0).userId());
    }

    @Test
    @DisplayName("REP-05: filtro cashShiftId incluye solo el turno indicado")
    void testRep05ShiftFilter() {
        User cashier = cashier(2, "Cajero A");
        CashShift shift1 = shift(1, cashier, "2026-11-27T10:00:00Z", null, "0.00", "0.00", null);
        CashShift shift2 = shift(2, cashier, "2026-11-27T11:00:00Z", null, "0.00", "0.00", null);
        when(cashShiftRepository.existsById(2)).thenReturn(true);
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(shift2, shift1));
        when(cashShiftSummaryCalculator.buildSummary(shift2)).thenReturn(zeroSummary());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, 2);

        assertEquals(1, response.shiftsCount());
        assertEquals(2, response.shifts().get(0).id());
        assertEquals(2, response.cashShiftId());
    }

    // ------------------------------------------------------------------
    // REP-06..REP-08: validaciones §4.1
    // ------------------------------------------------------------------

    @Test
    @DisplayName("REP-06: from > to responde 400 con el literal del rango")
    void testRep06InvalidRange() {
        ApiException ex = assertThrows(ApiException.class, () -> reportService.getCashBalanceReport(
                LocalDate.parse("2026-11-30"), LocalDate.parse("2026-11-01"), null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El rango de fechas no es válido", ex.getMessage());
    }

    @Test
    @DisplayName("REP-07: cashShiftId inexistente responde 404 con el literal M5")
    void testRep07ShiftNotFound() {
        when(cashShiftRepository.existsById(99)).thenReturn(false);
        ApiException ex = assertThrows(ApiException.class, () -> reportService.getCashBalanceReport(
                null, null, null, 99));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Turno de caja no encontrado", ex.getMessage());
    }

    @Test
    @DisplayName("REP-08: userId inexistente responde 404")
    void testRep08UserNotFound() {
        when(userRepository.existsById(99)).thenReturn(false);
        ApiException ex = assertThrows(ApiException.class, () -> reportService.getCashBalanceReport(
                null, null, 99, null));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Usuario no encontrado", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // REP-09..REP-11: consolidación
    // ------------------------------------------------------------------

    @Test
    @DisplayName("REP-09: sin turnos en el alcance, totales en cero y actas null")
    void testRep09EmptyScope() {
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, null);

        assertEquals(0, response.shiftsCount());
        assertTrue(response.shifts().isEmpty());
        assertEquals(0, ZERO.compareTo(response.totals().salesLcu()));
        assertEquals(0, ZERO.compareTo(response.totals().expectedCashLcu()));
        assertNull(response.totals().finalCountedCashLcu());
        assertNull(response.totals().differenceLcu());
    }

    @Test
    @DisplayName("REP-10: solo turnos OPEN, contado/diferencia null y esperados sumados")
    void testRep10OnlyOpenShifts() {
        User cashier = cashier(2, "Cajero A");
        CashShift open1 = shift(1, cashier, "2026-11-27T10:00:00Z", null, "0.00", "0.00", null);
        CashShift open2 = shift(2, cashier, "2026-11-27T11:00:00Z", null, "0.00", "0.00", null);
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(open1, open2));
        when(cashShiftSummaryCalculator.buildSummary(open1)).thenReturn(new CashShiftSummaryResponse(
                1L, 0L, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO,
                new BigDecimal("100.00"), new BigDecimal("5.00")));
        when(cashShiftSummaryCalculator.buildSummary(open2)).thenReturn(new CashShiftSummaryResponse(
                1L, 0L, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO,
                new BigDecimal("50.00"), new BigDecimal("2.50")));

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, null);

        assertEquals(2, response.shiftsCount());
        assertNull(response.totals().finalCountedCashLcu());
        assertNull(response.totals().differenceLcu());
        assertEquals(0, new BigDecimal("150.00").compareTo(response.totals().expectedCashLcu()));
        assertEquals(0, new BigDecimal("7.50").compareTo(response.totals().expectedCashFc()));
    }

    @Test
    @DisplayName("REP-11: cada fila expone el summary de M5 idéntico y statusLabel del enum")
    void testRep11SummaryReuse() {
        User cashier = cashier(2, "Cajero Principal");
        CashShift closed = shift(1, cashier, "2026-11-27T10:00:00Z", "2026-11-27T18:00:00Z",
                "200.00", "5.00", "569.00");
        CashShiftSummaryResponse shared = example63Summary();
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(closed));
        when(cashShiftSummaryCalculator.buildSummary(closed)).thenReturn(shared);
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of());

        CashBalanceReportResponse response = reportService.getCashBalanceReport(null, null, null, null);

        assertEquals(1, response.shifts().size());
        assertSame(shared, response.shifts().get(0).summary());
        assertEquals("CLOSED", response.shifts().get(0).status());
        assertEquals("Cerrado", response.shifts().get(0).statusLabel());
        assertEquals(0, new BigDecimal("200.00").compareTo(response.shifts().get(0).initialCashLcu()));
    }

    // ------------------------------------------------------------------
    // REP-12: operativo del ejemplo §4.2
    // ------------------------------------------------------------------

    @Test
    @DisplayName("REP-12: operativo del ejemplo §4.2 con pagos en orden de catálogo")
    void testRep12OperationsExample() {
        User cashier = cashier(2, "Carla Cajera");
        CashShift open = shift(1, cashier, "2026-11-27T10:00:00Z", null, "0.00", "0.00", null);
        Invoice example = invoice(100, open, "2026-11-15T14:00:00Z", "620.00", "99.20", "10.80", "730.00");
        example.setClientName("María Pérez");
        example.setClientTaxId("V-12345678");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(example));
        when(voidInvoiceRepository.findByInvoiceIdIn(List.of(100))).thenReturn(List.of());
        when(paymentRepository.findByInvoiceId(100)).thenReturn(List.of(
                payment(10, PaymentMethod.CASH_FC, "0.00", "10.00", "0.00", "0.00"),
                payment(11, PaymentMethod.CASH_LCU, "449.20", "0.00", "90.00", "0.00")));
        when(purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of());

        OperationsReportResponse response = reportService.getOperationsReport(
                LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"), null, null);

        assertEquals(1, response.sales().invoicesCount());
        assertEquals(0, new BigDecimal("620.00").compareTo(response.sales().subtotalLcu()));
        assertEquals(0, new BigDecimal("99.20").compareTo(response.sales().taxLcu()));
        assertEquals(0, new BigDecimal("10.80").compareTo(response.sales().igtfLcu()));
        assertEquals(0, new BigDecimal("730.00").compareTo(response.sales().totalLcu()));
        assertEquals(0, response.voids().voidedInvoicesCount());
        assertEquals(0, ZERO.compareTo(response.voids().voidedTotalLcu()));
        assertEquals(0, response.voids().reintegratedCount());
        assertEquals(0, response.voids().wasteCount());
        assertEquals(2, response.paymentsByMethod().size());
        assertEquals("CASH_LCU", response.paymentsByMethod().get(0).paymentMethod());
        assertEquals("Efectivo LCU", response.paymentsByMethod().get(0).paymentMethodLabel());
        assertEquals(1, response.paymentsByMethod().get(0).transactionsCount());
        assertEquals(0, new BigDecimal("449.20").compareTo(response.paymentsByMethod().get(0).amountPaidLcu()));
        assertEquals(0, new BigDecimal("90.00").compareTo(response.paymentsByMethod().get(0).changeGivenLcu()));
        assertEquals("CASH_FC", response.paymentsByMethod().get(1).paymentMethod());
        assertEquals("Efectivo Divisa", response.paymentsByMethod().get(1).paymentMethodLabel());
        assertEquals(0, new BigDecimal("10.00").compareTo(response.paymentsByMethod().get(1).amountPaidFc()));
        assertEquals(0, response.purchases().invoicesCount());
        assertEquals(0, ZERO.compareTo(response.purchases().totalLcu()));
    }
}