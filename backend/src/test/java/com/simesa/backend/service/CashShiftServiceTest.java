package com.simesa.backend.service;

import com.simesa.backend.dto.CashShiftCloseRequest;
import com.simesa.backend.dto.CashShiftCloseResponse;
import com.simesa.backend.dto.CashShiftOpenRequest;
import com.simesa.backend.dto.CashShiftResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
import com.simesa.backend.model.VoidInvoice;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.InventoryAction;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.PaymentRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para CashShiftService (CS-01..CS-14 de
 * {@code MODULO5_BACKEND_SPEC.md §9.1}). Mockito puro, sin contexto Spring.
 * CS-10 reproduce el arqueo numérico del ejemplo §6.3 (turno del cajero:
 * apertura 200.00 / 5.00, cobro mixto con IGTF 10.80 y vuelto 90.00).
 */
@ExtendWith(MockitoExtension.class)
class CashShiftServiceTest {

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private VoidInvoiceRepository voidInvoiceRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CashShiftService cashShiftService;

    private User cashier;
    private CashShift shift;

    @BeforeEach
    void setUp() {
        cashier = new User();
        cashier.setId(5);
        cashier.setFullName("Carla Cajera");
        cashier.setRole(new Role("cashier", "Cajero"));
        shift = new CashShift();
        shift.setId(1);
        shift.setUser(cashier);
        shift.setOpenedAt(OffsetDateTime.now());
        shift.setInitialCashLcu(new BigDecimal("200.00"));
        shift.setInitialCashFc(new BigDecimal("5.00"));
        shift.setStatus(CashShiftStatus.OPEN);
    }

    private Invoice invoice(Integer id, String totalAmount, String igtfAmount) {
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setCashShift(shift);
        invoice.setSequentialNumber("FAC-000001");
        invoice.setSubtotal(new BigDecimal("620.00"));
        invoice.setTaxAmount(new BigDecimal("99.20"));
        invoice.setIgtfAmount(new BigDecimal(igtfAmount));
        invoice.setTotalAmount(new BigDecimal(totalAmount));
        return invoice;
    }

    private Payment payment(PaymentMethod method, String lcu, String fc, String changeLcu, String changeFc) {
        Payment payment = new Payment();
        payment.setId(10);
        payment.setPaymentMethod(method);
        payment.setAmountPaidLcu(new BigDecimal(lcu));
        payment.setAmountPaidFc(new BigDecimal(fc));
        payment.setChangeGivenLcu(new BigDecimal(changeLcu));
        payment.setChangeGivenFc(new BigDecimal(changeFc));
        return payment;
    }

    /** Ejemplo §6.3: una factura con cobro mixto CASH_FC 10 + CASH_LCU 449.20, IGTF 10.80, vuelto 90. */
    private void stubExample63Invoices() {
        Invoice example = invoice(100, "730.00", "10.80");
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of(example));
        when(paymentRepository.findByInvoiceId(100)).thenReturn(List.of(
                payment(PaymentMethod.CASH_FC, "0", "10.00", "0", "0"),
                payment(PaymentMethod.CASH_LCU, "449.20", "0", "90.00", "0")));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());
    }

    // ------------------------------------------------------------------
    // CS-01..CS-04: apertura
    // ------------------------------------------------------------------

    @Test
    @DisplayName("CS-01: Apertura válida sella userId del autenticado, OPEN y openedAt UTC")
    void testOpenCashShiftValid() {
        when(userRepository.findByIdForUpdate(5)).thenReturn(Optional.of(cashier));
        when(cashShiftRepository.existsByUserIdAndStatus(5, CashShiftStatus.OPEN)).thenReturn(false);
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftResponse response = cashShiftService.openCashShift(
                new CashShiftOpenRequest(new BigDecimal("200.00"), new BigDecimal("5.00")), 5);

        assertEquals(5, response.userId());
        assertEquals("Carla Cajera", response.userFullName());
        assertEquals(CashShiftStatus.OPEN, response.status());
        assertEquals("Abierto", response.statusLabel());
        assertNotNull(response.openedAt());
        assertEquals(0, new BigDecimal("200.00").compareTo(response.initialCashLcu()));
        ArgumentCaptor<CashShift> captor = ArgumentCaptor.forClass(CashShift.class);
        verify(cashShiftRepository).save(captor.capture());
        assertEquals("SYNCED", captor.getValue().getSyncStatus());
        assertNull(captor.getValue().getClosedAt());
    }

    @Test
    @DisplayName("CS-02: Apertura con fondos por defecto 0.00 cuando el request los omite")
    void testOpenCashShiftDefaults() {
        when(userRepository.findByIdForUpdate(5)).thenReturn(Optional.of(cashier));
        when(cashShiftRepository.existsByUserIdAndStatus(5, CashShiftStatus.OPEN)).thenReturn(false);
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftResponse response = cashShiftService.openCashShift(new CashShiftOpenRequest(null, null), 5);

        assertEquals(0, BigDecimal.ZERO.compareTo(response.initialCashLcu()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.initialCashFc()));
    }

    @Test
    @DisplayName("CS-03: Un turno abierto por cajero: segunda apertura responde 409 sin escritura")
    void testOpenCashShiftDuplicate() {
        when(userRepository.findByIdForUpdate(5)).thenReturn(Optional.of(cashier));
        when(cashShiftRepository.existsByUserIdAndStatus(5, CashShiftStatus.OPEN)).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> cashShiftService.openCashShift(
                new CashShiftOpenRequest(null, null), 5));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Ya tiene un turno de caja abierto", ex.getMessage());
        verify(cashShiftRepository, never()).save(any(CashShift.class));
    }

    @Test
    @DisplayName("CS-04: Fondo inicial negativo responde 400 (Bean Validation en el DTO)")
    void testOpenCashShiftNegativeFunds() {
        // La anotación @DecimalMin del DTO aplica en la capa web (@Valid); esta prueba valida
        // el DTO directamente (sin contexto Spring) para asegurar el literal §4.8.
        CashShiftOpenRequest request = new CashShiftOpenRequest(new BigDecimal("-1.00"), null);
        jakarta.validation.Validator validator = jakarta.validation.Validation
                .buildDefaultValidatorFactory().getValidator();
        var violations = validator.validate(request);
        assertEquals(1, violations.size());
        assertEquals("El fondo inicial en moneda local no puede ser negativo",
                violations.iterator().next().getMessage());
        verifyNoInteractions(cashShiftRepository);
    }

    // ------------------------------------------------------------------
    // CS-05..CS-09: consultas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("CS-05: GET /active sin turno abierto responde 404")
    void testGetActiveCashShiftNotFound() {
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class, () -> cashShiftService.getActiveCashShift(5));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("No tiene un turno de caja abierto", ex.getMessage());
    }

    @Test
    @DisplayName("CS-06: GET /active con turno devuelve la respuesta con summary")
    void testGetActiveCashShiftWithSummary() {
        stubExample63Invoices();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));

        CashShiftResponse response = cashShiftService.getActiveCashShift(5);

        assertNotNull(response.summary());
        assertEquals(1L, response.summary().invoicesCount());
        assertEquals(0L, response.summary().voidedInvoicesCount());
        assertEquals(0, new BigDecimal("730.00").compareTo(response.summary().totalInvoicedLcu()));
        assertEquals(0, new BigDecimal("449.20").compareTo(response.summary().cashPaidLcu()));
        assertEquals(0, new BigDecimal("10.00").compareTo(response.summary().cashPaidFc()));
        assertEquals(0, new BigDecimal("90.00").compareTo(response.summary().changeGivenLcu()));
        assertEquals(0, new BigDecimal("10.80").compareTo(response.summary().igtfCollectedLcu()));
        assertEquals(0, new BigDecimal("570.00").compareTo(response.summary().expectedCashLcu()));
        assertEquals(0, new BigDecimal("15.00").compareTo(response.summary().expectedCashFc()));
    }

    @Test
    @DisplayName("CS-07: GET lista: cashier ve solo sus turnos (filtro implícito)")
    void testListCashShiftsCashierImplicitFilter() {
        CashShift own = shift;
        CashShift other = new CashShift();
        other.setId(2);
        User another = new User();
        another.setId(9);
        other.setUser(another);
        other.setOpenedAt(own.getOpenedAt().minusHours(1));
        when(cashShiftRepository.findByUserId(5)).thenReturn(List.of(own, other));

        List<CashShiftResponse> responses = cashShiftService.getCashShifts(5, "cashier", null, null);

        assertEquals(2, responses.size());
        assertEquals(5, responses.get(0).userId());
        assertEquals(9, responses.get(1).userId());
        verify(cashShiftRepository).findByUserId(5);
        verify(cashShiftRepository, never()).findAllByOrderByOpenedAtDesc();
    }

    @Test
    @DisplayName("CS-08: GET lista: cashier con userId ajeno responde 403")
    void testListCashShiftsCashierForeignUserId() {
        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftService.getCashShifts(5, "cashier", 9, null));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("Solo un administrador puede consultar turnos de otros cajeros", ex.getMessage());
    }

    @Test
    @DisplayName("CS-09: GET /{id} ajeno para cashier responde 403")
    void testGetCashShiftForeignForCashier() {
        CashShift foreign = new CashShift();
        foreign.setId(2);
        User another = new User();
        another.setId(9);
        foreign.setUser(another);
        when(cashShiftRepository.findById(2)).thenReturn(Optional.of(foreign));

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftService.getCashShift(2, 5, "cashier"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("Solo un administrador puede consultar turnos de otros cajeros", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // CS-10..CS-14: cierre/arqueo (§6.4, ejemplo §6.3)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("CS-10: Cierre reproduce el arqueo del ejemplo §6.3 (570.00/15.00, -1.00 Faltante)")
    void testCloseCashShiftArqueoExample() {
        stubExample63Invoices();
        when(cashShiftRepository.findByIdForUpdate(1)).thenReturn(Optional.of(shift));
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftCloseResponse acta = cashShiftService.closeCashShift(
                1, new CashShiftCloseRequest(new BigDecimal("569.00")), 5, "cashier");

        assertEquals(CashShiftStatus.CLOSED, acta.status());
        assertEquals("Cerrado", acta.statusLabel());
        assertNotNull(acta.closedAt());
        assertEquals(0, new BigDecimal("569.00").compareTo(acta.finalCountedCash()));
        assertEquals(0, new BigDecimal("570.00").compareTo(acta.expectedCashLcu()));
        assertEquals(0, new BigDecimal("15.00").compareTo(acta.expectedCashFc()));
        assertEquals(0, new BigDecimal("-1.00").compareTo(acta.difference()));
        assertEquals("Faltante", acta.differenceLabel());
        // El acta sella syncStatus en la misma transacción
        ArgumentCaptor<CashShift> captor = ArgumentCaptor.forClass(CashShift.class);
        verify(cashShiftRepository).save(captor.capture());
        assertEquals("SYNCED", captor.getValue().getSyncStatus());
    }

    @Test
    @DisplayName("CS-11: Cierre de turno ajeno por cashier responde 403")
    void testCloseCashShiftForeignCashier() {
        CashShift foreign = new CashShift();
        foreign.setId(2);
        User another = new User();
        another.setId(9);
        foreign.setUser(another);
        when(cashShiftRepository.findByIdForUpdate(2)).thenReturn(Optional.of(foreign));

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftService.closeCashShift(2, new CashShiftCloseRequest(BigDecimal.ONE), 5, "cashier"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("Solo el cajero del turno o un administrador pueden cerrarlo", ex.getMessage());
    }

    @Test
    @DisplayName("CS-12: Re-cierre responde 409 y el acta queda intacta")
    void testCloseCashShiftAlreadyClosed() {
        shift.setStatus(CashShiftStatus.CLOSED);
        shift.setFinalCountedCash(new BigDecimal("569.00"));
        shift.setClosedAt(OffsetDateTime.now());
        when(cashShiftRepository.findByIdForUpdate(1)).thenReturn(Optional.of(shift));

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftService.closeCashShift(1, new CashShiftCloseRequest(BigDecimal.ONE), 5, "admin"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("El turno de caja ya está cerrado", ex.getMessage());
        verify(cashShiftRepository, never()).save(any(CashShift.class));
        assertEquals(0, new BigDecimal("569.00").compareTo(shift.getFinalCountedCash()));
    }

    @Test
    @DisplayName("CS-13: Cierre con conteo exacto diferencia 0.00 = Cuadrado")
    void testCloseCashShiftSquared() {
        stubExample63Invoices();
        when(cashShiftRepository.findByIdForUpdate(1)).thenReturn(Optional.of(shift));
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftCloseResponse acta = cashShiftService.closeCashShift(
                1, new CashShiftCloseRequest(new BigDecimal("570.00")), 5, "cashier");

        assertEquals(0, BigDecimal.ZERO.compareTo(acta.difference()));
        assertEquals("Cuadrado", acta.differenceLabel());
    }

    @Test
    @DisplayName("CS-14: El arqueo excluye las facturas anuladas del esperado (§6.5)")
    void testCloseCashShiftExcludesVoidedInvoices() {
        Invoice voided = invoice(100, "730.00", "10.80");
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of(voided));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of(voidRow(voided)));
        when(cashShiftRepository.findByIdForUpdate(1)).thenReturn(Optional.of(shift));
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftCloseResponse acta = cashShiftService.closeCashShift(
                1, new CashShiftCloseRequest(new BigDecimal("200.00")), 5, "cashier");

        // Solo el fondo inicial: la anulada no aporta pagos ni IGTF
        assertEquals(0, new BigDecimal("200.00").compareTo(acta.expectedCashLcu()));
        assertEquals(0, new BigDecimal("5.00").compareTo(acta.expectedCashFc()));
        assertEquals(0L, acta.summary().invoicesCount());
        assertEquals(1L, acta.summary().voidedInvoicesCount());
        verifyNoInteractions(paymentRepository);
    }

    private VoidInvoice voidRow(Invoice invoice) {
        VoidInvoice row = new VoidInvoice();
        row.setId(1);
        row.setInvoice(invoice);
        row.setReason("Prueba de anulación");
        row.setInventoryAction(InventoryAction.REINTEGRATE);
        row.setSequentialNumber("ANU-000001");
        return row;
    }

    @Test
    @DisplayName("Cierre de turno inexistente responde 404")
    void testCloseCashShiftNotFound() {
        when(cashShiftRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftService.closeCashShift(99, new CashShiftCloseRequest(BigDecimal.ONE), 5, "admin"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Turno de caja no encontrado", ex.getMessage());
    }

    @Test
    @DisplayName("Listado admin sin filtros usa el orden openedAt DESC y no incluye summary")
    void testListCashShiftsAdminAll() {
        CashShift newer = shift;
        CashShift older = new CashShift();
        older.setId(2);
        older.setUser(cashier);
        older.setOpenedAt(newer.getOpenedAt().minusHours(1));
        when(cashShiftRepository.findAllByOrderByOpenedAtDesc()).thenReturn(List.of(older, newer));

        List<CashShiftResponse> responses = cashShiftService.getCashShifts(5, "admin", null, null);

        assertEquals(2, responses.size());
        assertEquals(1, responses.get(0).id());
        assertNull(responses.get(0).summary());
        verify(cashShiftRepository, never()).findByUserId(anyInt());
    }

    @Test
    @DisplayName("Listado admin con filtro combinable userId + status")
    void testListCashShiftsAdminFiltered() {
        when(cashShiftRepository.findByUserIdAndStatus(5, CashShiftStatus.CLOSED)).thenReturn(List.of(shift));

        List<CashShiftResponse> responses = cashShiftService.getCashShifts(9, "admin", 5, CashShiftStatus.CLOSED);

        assertEquals(1, responses.size());
        verify(cashShiftRepository).findByUserIdAndStatus(5, CashShiftStatus.CLOSED);
    }
}