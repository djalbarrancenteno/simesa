package com.simesa.backend.service;

import com.simesa.backend.dto.CollectPaymentRequest;
import com.simesa.backend.dto.InvoiceResponse;
import com.simesa.backend.dto.PaymentRequestItem;
import com.simesa.backend.dto.PrebillResponse;
import com.simesa.backend.dto.VoidInvoiceRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.InventoryAdjustment;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.InvoiceDetail;
import com.simesa.backend.model.ItemModifier;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.model.User;
import com.simesa.backend.model.VoidInvoice;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.InventoryAction;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.model.enums.TableStatus;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para InvoiceService (INV/PAY/VOID/GET de
 * {@code MODULO5_BACKEND_SPEC.md §§9.2 y 9.3}). Mockito puro, sin contexto Spring.
 * PAY-01 reproduce el ejemplo numérico §6.3 completo (subtotal 620.00, IVA 99.20,
 * IGTF 10.80, total 730.00, vuelto 90.00 en el último efectivo, FAC-000001 con tasa
 * sellada 36.0000) y VOID/GET cubren consulta y anulación (§9.3).
 */
@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceDetailRepository invoiceDetailRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private VoidInvoiceRepository voidInvoiceRepository;

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private SystemConfigRepository systemConfigRepository;

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ItemModifierRepository itemModifierRepository;

    @Mock
    private OrderService orderService;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private SupplyRepository supplyRepository;

    @Mock
    private InventoryAdjustmentRepository inventoryAdjustmentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InvoiceService invoiceService;

    private User cashier;
    private CashShift shift;
    private DiningTable table;
    private CustomerOrder order;
    private SystemConfig config;
    private Product pasta;
    private Product jugo;
    private Product tequenos;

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

        table = new DiningTable();
        table.setId(30);
        table.setNumberIdentifier("M-03");

        order = new CustomerOrder();
        order.setId(47);
        order.setTable(table);
        order.setUser(cashier);
        order.setDinersCount(2);
        order.setStatus(OrderStatus.PREBILL);

        config = new SystemConfig();
        config.setId(1);
        config.setCompanyName("Restaurante SIMESA");
        config.setCompanyTaxId("J-00000000-0");
        config.setAddress("Dirección principal del establecimiento");
        config.setPhone("0000-0000000");
        config.setExchangeRate(new BigDecimal("36.0000"));
        config.setIvaPercentage(new BigDecimal("16.00"));
        config.setIgtfPercentage(new BigDecimal("3.00"));

        pasta = new Product();
        pasta.setId(21);
        pasta.setName("Pasta Carbonara");
        pasta.setBasePrice(new BigDecimal("250.00"));
        pasta.setIsComposite(true);
        pasta.setStockCurrent(BigDecimal.TEN);

        jugo = new Product();
        jugo.setId(22);
        jugo.setName("Jugo de Mora");
        jugo.setBasePrice(new BigDecimal("80.00"));
        jugo.setIsComposite(false);
        jugo.setStockCurrent(BigDecimal.TEN);

        tequenos = new Product();
        tequenos.setId(23);
        tequenos.setName("Tequeños");
        tequenos.setBasePrice(new BigDecimal("120.00"));
        tequenos.setIsComposite(false);
        tequenos.setStockCurrent(BigDecimal.TEN);
    }

    /** Ítem 305 del ejemplo §6.3: Pasta Carbonara x2 con modificador +20.00 (precio efectivo 270). */
    private OrderItem pastaItem() {
        OrderItem item = new OrderItem();
        item.setId(305);
        item.setOrder(order);
        item.setProduct(pasta);
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("250.00"));
        item.setStatus(ItemStatus.DELIVERED);
        return item;
    }

    private OrderItem jugoItem() {
        OrderItem item = new OrderItem();
        item.setId(306);
        item.setOrder(order);
        item.setProduct(jugo);
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("80.00"));
        item.setStatus(ItemStatus.DELIVERED);
        return item;
    }

    private OrderItem cancelledItem() {
        OrderItem item = new OrderItem();
        item.setId(307);
        item.setOrder(order);
        item.setProduct(tequenos);
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("120.00"));
        item.setStatus(ItemStatus.CANCELLED);
        return item;
    }

    private ItemModifier modifier(String name, String cost) {
        ItemModifier modifier = new ItemModifier();
        modifier.setModifierName(name);
        modifier.setAdditionalCost(new BigDecimal(cost));
        return modifier;
    }

    /** Fixture compartido (leniente): pruebas que fallan antes del cálculo no usan todos los stubs. */
    private void stubExample63Order() {
        lenient().when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        lenient().when(orderItemRepository.findByOrderId(47))
                .thenReturn(new ArrayList<>(Arrays.asList(pastaItem(), jugoItem(), cancelledItem())));
        lenient().when(itemModifierRepository.findByOrderItemId(305))
                .thenReturn(List.of(modifier("Extra queso cheddar", "20.00")));
        lenient().when(itemModifierRepository.findByOrderItemId(306)).thenReturn(List.of());
        lenient().when(systemConfigRepository.findById(1)).thenReturn(Optional.of(config));
    }

    /** Factura del ejemplo §6.3 (FAC-000001, 620/99.20/10.80/730, tasa sellada 36). */
    private Invoice exampleInvoice() {
        Invoice invoice = new Invoice();
        invoice.setId(500);
        invoice.setOrder(order);
        invoice.setCashShift(shift);
        invoice.setSequentialNumber("FAC-000001");
        invoice.setEmissionDate(OffsetDateTime.now());
        invoice.setSubtotal(new BigDecimal("620.00"));
        invoice.setTaxAmount(new BigDecimal("99.20"));
        invoice.setIgtfAmount(new BigDecimal("10.80"));
        invoice.setTotalAmount(new BigDecimal("730.00"));
        invoice.setClientName("María Pérez");
        invoice.setClientTaxId("V-12345678");
        invoice.setExchangeRate(new BigDecimal("36.0000"));
        return invoice;
    }

    private InvoiceDetail exampleDetail(Integer id, String name, int quantity, String unitPrice) {
        InvoiceDetail detail = new InvoiceDetail();
        detail.setId(id);
        detail.setProductName(name);
        detail.setQuantity(quantity);
        detail.setUnitPrice(new BigDecimal(unitPrice));
        detail.setSubtotal(new BigDecimal(unitPrice).multiply(BigDecimal.valueOf(quantity)));
        return detail;
    }

    // ------------------------------------------------------------------
    // INV-01..INV-08: precuenta (§4.3)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("INV-01: Precuenta válida desde SENT delega la transición y responde 201")
    void testPrebillFromSent() {
        order.setStatus(OrderStatus.SENT);
        stubExample63Order();

        InvoiceService.PrebillResult result = invoiceService.generatePrebill(47, 5, "cashier");

        assertTrue(result.created());
        assertEquals(OrderStatus.PREBILL, result.response().status());
        assertEquals("Precuenta", result.response().statusLabel());
        verify(orderService).applyStatusTransition(47, OrderStatus.PREBILL, 5, "cashier", null);
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("INV-02: Idempotencia: re-prebill sobre PREBILL responde 200 sin nueva transición")
    void testPrebillIdempotent() {
        stubExample63Order();

        InvoiceService.PrebillResult result = invoiceService.generatePrebill(47, 5, "cashier");

        assertFalse(result.created());
        verify(orderService, never()).applyStatusTransition(anyInt(), any(OrderStatus.class),
                anyInt(), any(), any());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("INV-03: RN-01: ítem PENDING delega el 409 de OrderService (literal M3)")
    void testPrebillRn01Pending() {
        order.setStatus(OrderStatus.SENT);
        stubExample63Order();
        // Un ítem PENDING: la delegación a OrderService responde 409 con el literal M3.
        when(orderService.applyStatusTransition(eq(47), eq(OrderStatus.PREBILL), eq(5), eq("cashier"), any()))
                .thenThrow(ApiException.conflict("No se puede generar la precuenta: existen ítems pendientes o en preparación"));

        ApiException ex = assertThrows(ApiException.class, () -> invoiceService.generatePrebill(47, 5, "cashier"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("No se puede generar la precuenta: existen ítems pendientes o en preparación", ex.getMessage());
    }

    @Test
    @DisplayName("INV-04: Comanda sin ítems no anulados responde 409")
    void testPrebillNoActiveItems() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(cancelledItem()));

        ApiException ex = assertThrows(ApiException.class, () -> invoiceService.generatePrebill(47, 5, "cashier"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La comanda no tiene ítems para facturar", ex.getMessage());
    }

    @Test
    @DisplayName("INV-05: Precuenta sobre PAID/CANCELLED responde 409 terminales M3")
    void testPrebillTerminalStates() {
        order.setStatus(OrderStatus.PAID);
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(47)).thenReturn(new ArrayList<>(List.of(jugoItem())));

        ApiException paidEx = assertThrows(ApiException.class, () -> invoiceService.generatePrebill(47, 5, "cashier"));
        assertEquals("No se puede modificar una comanda cobrada", paidEx.getMessage());

        order.setStatus(OrderStatus.CANCELLED);
        ApiException cancelledEx = assertThrows(ApiException.class, () -> invoiceService.generatePrebill(47, 5, "cashier"));
        assertEquals("No se puede modificar una comanda anulada", cancelledEx.getMessage());
    }

    @Test
    @DisplayName("INV-06: Precuenta excluye anulados y respeta lineTotal = cantidad × (base + modificadores)")
    void testPrebillExcludesCancelledAndLineTotals() {
        stubExample63Order();

        PrebillResponse response = invoiceService.generatePrebill(47, 5, "cashier").response();

        assertEquals(2, response.items().size());
        assertEquals("Pasta Carbonara", response.items().get(0).productName());
        assertEquals(0, new BigDecimal("20.00").compareTo(response.items().get(0).modifiersTotal()));
        assertEquals(0, new BigDecimal("540.00").compareTo(response.items().get(0).lineTotal()));
        assertEquals(0, new BigDecimal("80.00").compareTo(response.items().get(1).lineTotal()));
        assertEquals(0, new BigDecimal("620.00").compareTo(response.subtotal()));
    }

    @Test
    @DisplayName("INV-07: Precuenta equivalentes FC a 2 dec con concordancia matemática")
    void testPrebillFcEquivalents() {
        stubExample63Order();

        PrebillResponse response = invoiceService.generatePrebill(47, 5, "cashier").response();

        assertEquals(0, new BigDecimal("17.22").compareTo(response.subtotalFc()));
        assertEquals(0, new BigDecimal("2.76").compareTo(response.taxAmountFc()));
        assertEquals(0, new BigDecimal("19.98").compareTo(response.totalAmountFc()));
        assertEquals(0, response.subtotalFc().add(response.taxAmountFc()).compareTo(response.totalAmountFc()));
        assertEquals(0, new BigDecimal("16.00").compareTo(response.taxRate()));
        assertEquals(0, new BigDecimal("3.00").compareTo(response.igtfRate()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.igtfAmount()));
    }

    @Test
    @DisplayName("INV-08: Precuenta expone company de system_config (RF-30)")
    void testPrebillCompanyBlock() {
        stubExample63Order();

        PrebillResponse response = invoiceService.generatePrebill(47, 5, "cashier").response();

        assertNotNull(response.company());
        assertEquals("Restaurante SIMESA", response.company().companyName());
        assertEquals("J-00000000-0", response.company().companyTaxId());
        assertEquals("Dirección principal del establecimiento", response.company().address());
    }

    @Test
    @DisplayName("Precuenta de comanda inexistente responde 404")
    void testPrebillOrderNotFound() {
        when(customerOrderRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> invoiceService.generatePrebill(99, 5, "cashier"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Comanda no encontrada", ex.getMessage());
    }
    // ------------------------------------------------------------------
    // PAY-01..PAY-21: cobro (§4.4, ejemplo §6.3)
    // ------------------------------------------------------------------

    /** Cobro del ejemplo §6.3: CASH_FC 10.00 + CASH_LCU 449.20, vuelto en LCU. */
    private CollectPaymentRequest example63Request() {
        return new CollectPaymentRequest(List.of(
                new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("10.00"), null),
                new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("449.20"), null, null)),
                "María Pérez", "V-12345678", "LCU");
    }

    @Test
    @DisplayName("PAY-01: Cobro del ejemplo §6.3: FAC-000001, IGTF 10.80, total 730, vuelto 90 en el último efectivo")
    void testCollectPaymentExample63() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        InvoiceResponse response = invoiceService.collectPayment(47, example63Request(), 5, "cashier");

        ArgumentCaptor<Invoice> invoiceCaptor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(invoiceCaptor.capture());
        Invoice saved = invoiceCaptor.getValue();
        assertEquals("FAC-000001", saved.getSequentialNumber());
        assertEquals(0, new BigDecimal("620.00").compareTo(saved.getSubtotal()));
        assertEquals(0, new BigDecimal("99.20").compareTo(saved.getTaxAmount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(saved.getIgtfAmount()));
        assertEquals(0, new BigDecimal("730.00").compareTo(saved.getTotalAmount()));
        assertEquals(0, new BigDecimal("36.0000").compareTo(saved.getExchangeRate()));
        assertEquals("María Pérez", saved.getClientName());
        assertEquals("V-12345678", saved.getClientTaxId());

        ArgumentCaptor<InvoiceDetail> detailCaptor = ArgumentCaptor.forClass(InvoiceDetail.class);
        verify(invoiceDetailRepository, times(2)).save(detailCaptor.capture());
        List<InvoiceDetail> details = detailCaptor.getAllValues();
        assertEquals("Pasta Carbonara", details.get(0).getProductName());
        assertEquals(0, new BigDecimal("270.00").compareTo(details.get(0).getUnitPrice()));
        assertEquals(0, new BigDecimal("540.00").compareTo(details.get(0).getSubtotal()));
        assertEquals(0, new BigDecimal("80.00").compareTo(details.get(1).getSubtotal()));
        assertEquals(0, details.get(0).getSubtotal().add(details.get(1).getSubtotal()).compareTo(saved.getSubtotal()));

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(paymentCaptor.capture());
        List<Payment> payments = paymentCaptor.getAllValues();
        assertEquals(PaymentMethod.CASH_FC, payments.get(0).getPaymentMethod());
        assertEquals(0, BigDecimal.ZERO.compareTo(payments.get(0).getChangeGivenLcu()));
        assertEquals(PaymentMethod.CASH_LCU, payments.get(1).getPaymentMethod());
        assertEquals(0, new BigDecimal("90.00").compareTo(payments.get(1).getChangeGivenLcu()));

        // Transición delegada (único punto de escritura de PAID; mesa AVAILABLE vía OrderService)
        verify(orderService).applyStatusTransition(47, OrderStatus.PAID, 5, "cashier", null);

        assertEquals("FAC-000001", response.sequentialNumber());
        assertEquals(0, new BigDecimal("36.0000").compareTo(response.exchangeRate()));
        assertFalse(response.voided());
    }

    @Test
    @DisplayName("PAY-02: RN-08 sin turno abierto (cashier) responde 409 con cero escrituras")
    void testCollectPaymentNoOpenShift() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 5, "cashier"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("No tiene un turno de caja abierto", ex.getMessage());
        verifyNoInteractions(invoiceRepository, invoiceDetailRepository, paymentRepository);
    }

    @Test
    @DisplayName("PAY-02 variante: RN-08 aplica también al admin (§11.23)")
    void testCollectPaymentNoOpenShiftForAdmin() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(9, CashShiftStatus.OPEN))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 9, "admin"));

        assertEquals("No tiene un turno de caja abierto", ex.getMessage());
        verifyNoInteractions(invoiceRepository);
    }

    @Test
    @DisplayName("PAY-03: Comanda SENT sin precuenta previa responde 409")
    void testCollectPaymentRequiresPrebill() {
        order.setStatus(OrderStatus.SENT);
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 5, "cashier"));

        assertEquals("La comanda debe estar en estado PREBILL antes del cobro", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-04: Cobro duplicado sobre comanda PAID responde 409")
    void testCollectPaymentDuplicate() {
        order.setStatus(OrderStatus.PAID);
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 5, "cashier"));

        assertEquals("No se puede modificar una comanda cobrada", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-05: RN-01 en el cobro: ítem PREPARING responde 409 sin escrituras")
    void testCollectPaymentRn01() {
        OrderItem preparing = pastaItem();
        preparing.setStatus(ItemStatus.PREPARING);
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(preparing));

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 5, "cashier"));

        assertEquals("No se puede cobrar: existen ítems pendientes o en preparación", ex.getMessage());
        verifyNoInteractions(invoiceRepository, invoiceDetailRepository, paymentRepository);
    }

    @Test
    @DisplayName("PAY-06: CASH_FC sin amountPaidFc responde 400")
    void testCollectPaymentCashFcWithoutAmount() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(jugoItem()));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_FC, null, null, null)), null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El pago en efectivo en divisas debe indicar un monto en divisas", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-07: CASH_FC con amountPaidLcu > 0 responde 400")
    void testCollectPaymentCashFcWithLcuAmount() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(jugoItem()));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_FC, new BigDecimal("50.00"), new BigDecimal("2.00"), null)),
                null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El pago en divisas no puede registrar monto en moneda local", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-08: Electrónico sin referenceNumber responde 400")
    void testCollectPaymentElectronicWithoutReference() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(jugoItem()));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.MOBILE_PAYMENT, new BigDecimal("100.00"), null, null)),
                null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El número de referencia es obligatorio para pagos electrónicos", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-09: Electrónico con amountPaidFc > 0 responde 400")
    void testCollectPaymentElectronicWithFc() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(jugoItem()));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.DEBIT_CARD, null, new BigDecimal("20.00"), "REF-1")),
                null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("Los pagos electrónicos se registran en moneda local", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-10: payments vacío responde 400")
    void testCollectPaymentEmptyList() {
        CollectPaymentRequest request = new CollectPaymentRequest(List.of(), null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("Debe indicar al menos un método de pago", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-11: 11 pagos responde 400 (máximo 10, §11.22)")
    void testCollectPaymentTooManyPayments() {
        List<PaymentRequestItem> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add(new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("10.00"), null, null));
        }
        CollectPaymentRequest request = new CollectPaymentRequest(eleven, null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El número de pagos excede el máximo de 10", ex.getMessage());
    }

    @Test
    @DisplayName("PAY-12: Cobertura insuficiente responde 409 con cero escrituras")
    void testCollectPaymentInsufficientCoverage() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        // Total precuenta 719.20; se paga solo 300 LCU
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("300.00"), null, null)),
                null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El monto pagado no cubre el total adeudado", ex.getMessage());
        verify(invoiceRepository, never()).save(any(Invoice.class));
        verifyNoInteractions(invoiceDetailRepository);
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(orderService, never()).applyStatusTransition(anyInt(), any(OrderStatus.class), anyInt(), any(), any());
    }
    @Test
    @DisplayName("PAY-13: IGTF solo sobre CASH_FC: electrónicos y CASH_LCU no generan IGTF (RN-02)")
    void testCollectPaymentIgtfOnlyOnCashFc() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        // CASH_LCU 500 + MOBILE_PAYMENT 219.20 + CASH_FC 10 → IGTF solo por los 10 FC = 10.80
        CollectPaymentRequest request = new CollectPaymentRequest(List.of(
                new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("500.00"), null, null),
                new PaymentRequestItem(PaymentMethod.MOBILE_PAYMENT, new BigDecimal("219.20"), null, "PMP-1"),
                new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("10.00"), null)),
                null, null, null);

        invoiceService.collectPayment(47, request, 5, "cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        assertEquals(0, new BigDecimal("10.80").compareTo(captor.getValue().getIgtfAmount()));
        assertEquals(0, new BigDecimal("730.00").compareTo(captor.getValue().getTotalAmount()));
    }

    @Test
    @DisplayName("PAY-14: Vuelto en FC (changeCurrency=FC) con restricción ≤ Σ amountPaidFc")
    void testCollectPaymentChangeInFc() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("30.00"), null)),
                null, null, "FC");

        invoiceService.collectPayment(47, request, 5, "cashier");

        // vuelto = 30×36 − 719.20 = 360.80 LCU → 360.80/36 = 10.02 FC (≤ 30 ✓)
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(0, new BigDecimal("10.02").compareTo(captor.getValue().getChangeGivenFc()));
        assertEquals(0, BigDecimal.ZERO.compareTo(captor.getValue().getChangeGivenLcu()));
    }

    @Test
    @DisplayName("PAY-15: Vuelto imposible (sobrepagado todo con tarjeta) responde 409")
    void testCollectPaymentImpossibleChange() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.DEBIT_CARD, new BigDecimal("1000.00"), null, "REF-99")),
                null, null, null);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El vuelto excede el efectivo entregado", ex.getMessage());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("PAY-16: Correlativo RN-03: dos cobros consecutivos FAC-000001/FAC-000002")
    void testCollectPaymentConsecutiveSequential() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        // Primera llamada: sin facturas previas; segunda: FAC-000001 ya registrada
        Invoice previous = exampleInvoice();
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class)))
                .thenReturn(List.of())
                .thenReturn(List.of(previous));

        InvoiceResponse first = invoiceService.collectPayment(47, example63Request(), 5, "cashier");
        InvoiceResponse second = invoiceService.collectPayment(47, example63Request(), 5, "cashier");

        assertEquals("FAC-000001", first.sequentialNumber());
        assertEquals("FAC-000002", second.sequentialNumber());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(invoiceRepository, times(2)).findTopByOrderBySequentialNumberDesc(pageableCaptor.capture());
        assertEquals(1, pageableCaptor.getAllValues().get(0).getPageSize());
    }

    @Test
    @DisplayName("PAY-17: Fallback del cliente facturado §11.7: request → comanda → Consumidor final/-")
    void testCollectPaymentClientFallback() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1) request manda
        invoiceService.collectPayment(47, example63Request(), 5, "cashier");
        ArgumentCaptor<Invoice> first = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository, times(1)).save(first.capture());
        assertEquals("María Pérez", first.getValue().getClientName());

        // 2) comanda manda (order con cliente, request sin datos)
        order.setClientName("Cliente de la Comanda");
        order.setClientTaxId("J-40500000-0");
        CollectPaymentRequest withoutClient = new CollectPaymentRequest(example63Request().payments(), null, null, "LCU");
        invoiceService.collectPayment(47, withoutClient, 5, "cashier");
        ArgumentCaptor<Invoice> second = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository, times(2)).save(second.capture());
        assertEquals("Cliente de la Comanda", second.getValue().getClientName());
        assertEquals("J-40500000-0", second.getValue().getClientTaxId());

        // 3) defaults: "Consumidor final" / "-"
        order.setClientName(null);
        order.setClientTaxId(null);
        invoiceService.collectPayment(47, withoutClient, 5, "cashier");
        ArgumentCaptor<Invoice> third = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository, times(3)).save(third.capture());
        assertEquals("Consumidor final", third.getValue().getClientName());
        assertEquals("-", third.getValue().getClientTaxId());
    }

    @Test
    @DisplayName("PAY-18: Cobro 100 % efectivo local: igtfAmount 0.00 y total = subtotal + taxAmount")
    void testCollectPaymentAllCashLcu() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("750.00"), null, null)),
                null, null, null);

        invoiceService.collectPayment(47, request, 5, "cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(captor.getValue().getIgtfAmount()));
        assertEquals(0, new BigDecimal("719.20").compareTo(captor.getValue().getTotalAmount()));
        // Vuelto: 750.00 − 719.20 = 30.80 en el único pago
        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(paymentCaptor.capture());
        assertEquals(0, new BigDecimal("30.80").compareTo(paymentCaptor.getValue().getChangeGivenLcu()));
    }

    @Test
    @DisplayName("PAY-19: Cobro 100 % electrónico: sin IGTF, sin vuelto, sin pagos en efectivo")
    void testCollectPaymentAllElectronic() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        CollectPaymentRequest request = new CollectPaymentRequest(List.of(
                new PaymentRequestItem(PaymentMethod.TRANSFER, new BigDecimal("419.20"), null, "TRF-1"),
                new PaymentRequestItem(PaymentMethod.CREDIT_CARD, new BigDecimal("300.00"), null, "CCR-2")),
                null, null, null);

        invoiceService.collectPayment(47, request, 5, "cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(captor.getValue().getIgtfAmount()));
        assertEquals(0, new BigDecimal("719.20").compareTo(captor.getValue().getTotalAmount()));
        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(paymentCaptor.capture());
        for (Payment payment : paymentCaptor.getAllValues()) {
            assertEquals(0, BigDecimal.ZERO.compareTo(payment.getChangeGivenLcu()));
            assertEquals(0, BigDecimal.ZERO.compareTo(payment.getChangeGivenFc()));
        }
    }

    @Test
    @DisplayName("PAY-20: El DTO de cobro no tiene campo de correlativo ni fecha ni tasa (nunca del cliente)")
    void testCollectPaymentDtoHasNoServerFields() {
        List<String> componentNames = Arrays.stream(CollectPaymentRequest.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
        assertFalse(componentNames.contains("sequentialNumber"));
        assertFalse(componentNames.contains("emissionDate"));
        assertFalse(componentNames.contains("exchangeRate"));
        List<String> itemComponents = Arrays.stream(PaymentRequestItem.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
        assertFalse(itemComponents.contains("sequentialNumber"));
        assertFalse(itemComponents.contains("emissionDate"));
        assertFalse(itemComponents.contains("exchangeRate"));
    }

    @Test
    @DisplayName("PAY-21: Sello de tasa §11.15: invoice.exchangeRate = snapshot de system_config al cobrar")
    void testCollectPaymentExchangeRateSealed() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        invoiceService.collectPayment(47, example63Request(), 5, "cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        assertEquals(0, new BigDecimal("36.0000").compareTo(captor.getValue().getExchangeRate()));
    }

    @Test
    @DisplayName("Cobro de comanda inexistente responde 404")
    void testCollectPaymentOrderNotFound() {
        when(customerOrderRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(99, example63Request(), 5, "cashier"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Comanda no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("Cobro sin ítems no anulados responde 409 (todos anulados)")
    void testCollectPaymentNoActiveItems() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(cancelledItem()));

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, example63Request(), 5, "cashier"));

        assertEquals("La comanda no tiene ítems para facturar", ex.getMessage());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("changeCurrency inválido responde 400")
    void testCollectPaymentInvalidChangeCurrency() {
        when(customerOrderRepository.findById(47)).thenReturn(Optional.of(order));
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(orderItemRepository.findByOrderId(47)).thenReturn(List.of(jugoItem()));
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("750.00"), null, null)),
                null, null, "USD");

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("La moneda del vuelto debe ser LCU o FC", ex.getMessage());
    }

    @Test
    @DisplayName("Vuelto que excede el efectivo entregado en LCU responde 409 (restricción 8b)")
    void testCollectPaymentChangeExceedsCash() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        // Cobertura = 200 LCU + 30 FC×36 = 1280 ≥ 719.20; vuelto = 1280 − 719.20 = 560.80
        // > efectivo LCU entregado (200 + 10.80 IGTF) ⇒ 409
        CollectPaymentRequest request = new CollectPaymentRequest(List.of(
                new PaymentRequestItem(PaymentMethod.CASH_LCU, new BigDecimal("200.00"), null, null),
                new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("30.00"), null)),
                null, null, "LCU");

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.collectPayment(47, request, 5, "cashier"));

        assertEquals("El vuelto excede el efectivo entregado", ex.getMessage());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("Default de changeCurrency: moneda del último efectivo (solo CASH_FC ⇒ FC)")
    void testCollectPaymentDefaultChangeCurrencyLastCash() {
        stubExample63Order();
        when(cashShiftRepository.findTopByUserIdAndStatusOrderByOpenedAtDesc(5, CashShiftStatus.OPEN))
                .thenReturn(List.of(shift));
        when(invoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceDetailRepository.save(any(InvoiceDetail.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        // Sin changeCurrency: último efectivo es CASH_FC ⇒ vuelto en FC
        CollectPaymentRequest request = new CollectPaymentRequest(
                List.of(new PaymentRequestItem(PaymentMethod.CASH_FC, null, new BigDecimal("30.00"), null)),
                null, null, null);

        invoiceService.collectPayment(47, request, 5, "cashier");

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(0, new BigDecimal("10.02").compareTo(captor.getValue().getChangeGivenFc()));
    }
    // ------------------------------------------------------------------
    // VOID-01..VOID-11 y GET-01..GET-03 (§9.3)
    // ------------------------------------------------------------------

    /** Detalles del ejemplo §6.3 con producto compuesto y simple. */
    private List<InvoiceDetail> exampleDetails() {
        return new ArrayList<>(List.of(
                exampleDetail(601, "Pasta Carbonara", 2, "270.00"),
                exampleDetail(602, "Jugo de Mora", 1, "80.00")));
    }

    private Supply supplyWithStock(Integer id, String stock) {
        Supply supply = new Supply();
        supply.setId(id);
        supply.setName("Harina");
        supply.setStockCurrent(new BigDecimal(stock));
        return supply;
    }

    private Recipe recipeLine(Supply supply, String quantity) {
        Recipe recipe = new Recipe();
        recipe.setSupply(supply);
        recipe.setQuantity(new BigDecimal(quantity));
        return recipe;
    }

    private User admin() {
        User admin = new User();
        admin.setId(9);
        admin.setFullName("Ana Admin");
        admin.setRole(new Role("admin", "Administrador"));
        admin.setIsActive(true);
        return admin;
    }

    private VoidInvoiceRequest voidRequest(InventoryAction action) {
        return new VoidInvoiceRequest("Error de caja duplicado", action);
    }

    /** Fixture de anulación (leniente): devuelve la factura del ejemplo §6.3. */
    private Invoice stubInvoiceForVoid() {
        Invoice invoice = exampleInvoice();
        lenient().when(invoiceRepository.findById(500)).thenReturn(Optional.of(invoice));
        lenient().when(voidInvoiceRepository.existsByInvoiceId(500)).thenReturn(false);
        lenient().when(userRepository.findById(9)).thenReturn(Optional.of(admin()));
        lenient().when(invoiceDetailRepository.findByInvoiceId(500)).thenReturn(exampleDetails());
        lenient().when(orderItemRepository.findByOrderId(47)).thenReturn(
                new ArrayList<>(Arrays.asList(pastaItem(), jugoItem())));
        lenient().when(paymentRepository.findByInvoiceId(500)).thenReturn(List.of());
        return invoice;
    }

    @Test
    @DisplayName("VOID-01: Anulación REINTEGRATE de compuesto devuelve stock por línea de receta")
    void testVoidReintegrateComposite() {
        stubInvoiceForVoid();
        Supply harina = supplyWithStock(41, "100");
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(harina, "0.50")));
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        InvoiceResponse response = invoiceService.voidInvoice(500, voidRequest(InventoryAction.REINTEGRATE), 9, "admin");

        // 0.50 × 2 (quantity del detalle) = 1.00 devuelto
        assertEquals(0, new BigDecimal("101.00").compareTo(harina.getStockCurrent()));
        verify(supplyRepository).save(harina);
        assertTrue(response.voided());
        assertEquals("ANU-000001", response.noteSequentialNumber());
        verify(inventoryAdjustmentRepository, never()).save(any(InventoryAdjustment.class));
    }

    @Test
    @DisplayName("VOID-02: Anulación REINTEGRATE de simple devuelve product.stockCurrent += quantity")
    void testVoidReintegrateSimple() {
        stubInvoiceForVoid();
        when(recipeRepository.findByProductId(anyInt())).thenReturn(List.of());
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        invoiceService.voidInvoice(500, voidRequest(InventoryAction.REINTEGRATE), 9, "admin");

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        // Jugo de Mora: stock 10 + 1 = 11
        assertEquals(0, new BigDecimal("11.00").compareTo(captor.getValue().getStockCurrent()));
    }

    @Test
    @DisplayName("VOID-03: Anulación WASTE de compuesto crea filas Merma por escritura directa (sin servicio)")
    void testVoidWasteComposite() {
        stubInvoiceForVoid();
        Supply harina = supplyWithStock(41, "100");
        when(recipeRepository.findByProductId(21)).thenReturn(List.of(recipeLine(harina, "0.50")));
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        InvoiceResponse response = invoiceService.voidInvoice(500, voidRequest(InventoryAction.WASTE), 9, "admin");

        // Sin movimiento de stock (el stock ya se dedujo al PREPARING, patrón M4 §4.4.4)
        assertEquals(0, new BigDecimal("100").compareTo(harina.getStockCurrent()));
        verify(supplyRepository, never()).save(any(Supply.class));
        verify(productRepository, never()).save(any(Product.class));
        // Fila de auditoría Merma por línea de receta, escritura directa al repositorio
        ArgumentCaptor<InventoryAdjustment> captor = ArgumentCaptor.forClass(InventoryAdjustment.class);
        verify(inventoryAdjustmentRepository).save(captor.capture());
        InventoryAdjustment adjustment = captor.getValue();
        assertEquals("negative", adjustment.getAdjustmentType());
        assertEquals("Merma", adjustment.getReason());
        assertEquals(0, new BigDecimal("1.00").compareTo(adjustment.getQuantity()));
        assertEquals(9, adjustment.getUser().getId());
        assertTrue(response.voided());
    }

    @Test
    @DisplayName("VOID-04: Anulación WASTE de simple no genera fila de ajuste")
    void testVoidWasteSimple() {
        stubInvoiceForVoid();
        when(recipeRepository.findByProductId(21)).thenReturn(List.of());
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        invoiceService.voidInvoice(500, voidRequest(InventoryAction.WASTE), 9, "admin");

        verifyNoInteractions(inventoryAdjustmentRepository, supplyRepository);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("VOID-05: Doble anulación responde 409")
    void testVoidAlreadyVoided() {
        stubInvoiceForVoid();
        when(voidInvoiceRepository.existsByInvoiceId(500)).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.voidInvoice(500, voidRequest(InventoryAction.REINTEGRATE), 9, "admin"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("La factura ya está anulada", ex.getMessage());
        verify(voidInvoiceRepository, never()).save(any(VoidInvoice.class));
    }

    @Test
    @DisplayName("VOID-06: Sin reason responde 400 (Bean Validation en el DTO)")
    void testVoidWithoutReason() {
        VoidInvoiceRequest request = new VoidInvoiceRequest("   ", InventoryAction.WASTE);
        jakarta.validation.Validator validator = jakarta.validation.Validation
                .buildDefaultValidatorFactory().getValidator();
        var violations = validator.validate(request);
        assertEquals(1, violations.size());
        assertEquals("El motivo de anulación es obligatorio", violations.iterator().next().getMessage());
    }

    @Test
    @DisplayName("VOID-08: La anulación no cambia comanda ni mesa (PAID terminal / AVAILABLE)")
    void testVoidDoesNotTouchOrderOrTable() {
        stubInvoiceForVoid();
        order.setStatus(OrderStatus.PAID);
        table.setStatus(TableStatus.AVAILABLE);
        when(recipeRepository.findByProductId(anyInt())).thenReturn(List.of());
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class))).thenReturn(List.of());
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        invoiceService.voidInvoice(500, voidRequest(InventoryAction.REINTEGRATE), 9, "admin");

        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(TableStatus.AVAILABLE, table.getStatus());
        verify(customerOrderRepository, never()).save(any(CustomerOrder.class));
        verify(orderService, never()).applyStatusTransition(anyInt(), any(OrderStatus.class), anyInt(), any(), any());
    }

    @Test
    @DisplayName("VOID-09/10: Tras la anulación, el resumen/arqueo del turno excluye la factura (§6.5)")
    void testVoidedInvoiceExcludedFromShift() {
        Invoice invoice = stubInvoiceForVoid();
        VoidInvoice row = new VoidInvoice();
        row.setInvoice(invoice);
        row.setSequentialNumber("ANU-000001");
        row.setReason("Error de caja duplicado");
        row.setInventoryAction(InventoryAction.WASTE);
        row.setCreatedAt(OffsetDateTime.now());
        row.setUser(admin());
        when(voidInvoiceRepository.findByInvoiceId(500)).thenReturn(List.of(row));
        when(invoiceDetailRepository.findByInvoiceId(500)).thenReturn(exampleDetails());
        when(paymentRepository.findByInvoiceId(500)).thenReturn(List.of());

        InvoiceResponse response = invoiceService.getInvoice(500, 5, "cashier");

        assertTrue(response.voided());
        assertEquals("ANU-000001", response.noteSequentialNumber());
        assertEquals("Error de caja duplicado", response.voidReason());
        assertEquals("WASTE", response.voidInventoryAction());
        assertEquals(9, response.voidedByUserId());
        // El turno cerrado no se reescribe: nada toca cash_shifts
        verify(cashShiftRepository, never()).save(any(CashShift.class));
    }

    @Test
    @DisplayName("VOID-11: Correlativo de la nota ANU-000001/ANU-000002 serie propia (§11.16)")
    void testVoidNoteSequentialSeries() {
        stubInvoiceForVoid();
        when(voidInvoiceRepository.save(any(VoidInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(recipeRepository.findByProductId(anyInt())).thenReturn(List.of());
        // Primera anulación: sin notas previas; segunda: ANU-000001 registrada
        VoidInvoice previousNote = new VoidInvoice();
        previousNote.setSequentialNumber("ANU-000001");
        when(voidInvoiceRepository.findTopByOrderBySequentialNumberDesc(any(Pageable.class)))
                .thenReturn(List.of())
                .thenReturn(List.of(previousNote));
        // La segunda anulación usa otra factura (la 500 ya quedó anulada; ambos usan la comanda 47)
        Invoice secondInvoice = exampleInvoice();
        secondInvoice.setId(501);
        secondInvoice.setSequentialNumber("FAC-000002");
        when(invoiceRepository.findById(501)).thenReturn(Optional.of(secondInvoice));
        when(voidInvoiceRepository.existsByInvoiceId(501)).thenReturn(false);
        when(invoiceDetailRepository.findByInvoiceId(501)).thenReturn(exampleDetails());
        when(paymentRepository.findByInvoiceId(501)).thenReturn(List.of());

        InvoiceResponse first = invoiceService.voidInvoice(500, voidRequest(InventoryAction.WASTE), 9, "admin");
        InvoiceResponse second = invoiceService.voidInvoice(501, voidRequest(InventoryAction.WASTE), 9, "admin");

        assertEquals("ANU-000001", first.noteSequentialNumber());
        assertEquals("ANU-000002", second.noteSequentialNumber());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(voidInvoiceRepository, times(2)).findTopByOrderBySequentialNumberDesc(pageableCaptor.capture());
        assertEquals(1, pageableCaptor.getAllValues().get(0).getPageSize());
    }

    @Test
    @DisplayName("VOID: Anulación de factura inexistente responde 404")
    void testVoidInvoiceNotFound() {
        when(invoiceRepository.findById(999)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.voidInvoice(999, voidRequest(InventoryAction.WASTE), 9, "admin"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Factura no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("GET-01: GET lista filtra por cashShiftId ordenado emissionDate DESC")
    void testGetInvoicesFilteredByShift() {
        Invoice newer = exampleInvoice();
        newer.setEmissionDate(OffsetDateTime.now());
        Invoice older = exampleInvoice();
        older.setId(501);
        older.setSequentialNumber("FAC-000002");
        older.setEmissionDate(newer.getEmissionDate().minusHours(1));
        when(cashShiftRepository.findById(1)).thenReturn(Optional.of(shift));
        when(invoiceRepository.findByCashShiftId(1)).thenReturn(List.of(older, newer));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        List<InvoiceResponse> responses = invoiceService.getInvoices(1, null, 5, "cashier");

        assertEquals(2, responses.size());
        assertEquals("FAC-000001", responses.get(0).sequentialNumber());
        assertEquals("FAC-000002", responses.get(1).sequentialNumber());
    }

    @Test
    @DisplayName("GET-01 variante: cashier con turno ajeno por filtro responde lista vacía (§11.24)")
    void testGetInvoicesForeignShiftForCashier() {
        CashShift foreign = new CashShift();
        foreign.setId(2);
        User another = new User();
        another.setId(9);
        foreign.setUser(another);
        when(cashShiftRepository.findById(2)).thenReturn(Optional.of(foreign));

        List<InvoiceResponse> responses = invoiceService.getInvoices(2, null, 5, "cashier");

        assertTrue(responses.isEmpty());
        verifyNoInteractions(invoiceRepository);
    }

    @Test
    @DisplayName("GET-02: GET factura ajena para cashier responde 403")
    void testGetInvoiceForeignForCashier() {
        CashShift foreign = new CashShift();
        foreign.setId(2);
        User another = new User();
        another.setId(9);
        foreign.setUser(another);
        Invoice invoice = exampleInvoice();
        invoice.setCashShift(foreign);
        when(invoiceRepository.findById(500)).thenReturn(Optional.of(invoice));

        ApiException ex = assertThrows(ApiException.class, () -> invoiceService.getInvoice(500, 5, "cashier"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("Solo un administrador puede consultar facturas de otros turnos", ex.getMessage());
    }

    @Test
    @DisplayName("GET-03: InvoiceResponse shape: detalles, pagos, tasa sellada y voided derivado")
    void testGetInvoiceShape() {
        Invoice invoice = exampleInvoice();
        when(invoiceRepository.findById(500)).thenReturn(Optional.of(invoice));
        when(invoiceDetailRepository.findByInvoiceId(500)).thenReturn(
                new ArrayList<>(List.of(exampleDetail(602, "Jugo de Mora", 1, "80.00"),
                        exampleDetail(601, "Pasta Carbonara", 2, "270.00"))));
        Payment cashFc = new Payment();
        cashFc.setId(701);
        cashFc.setPaymentMethod(PaymentMethod.CASH_FC);
        cashFc.setAmountPaidLcu(BigDecimal.ZERO);
        cashFc.setAmountPaidFc(new BigDecimal("10.00"));
        cashFc.setChangeGivenLcu(BigDecimal.ZERO);
        cashFc.setChangeGivenFc(BigDecimal.ZERO);
        Payment cashLcu = new Payment();
        cashLcu.setId(702);
        cashLcu.setPaymentMethod(PaymentMethod.CASH_LCU);
        cashLcu.setAmountPaidLcu(new BigDecimal("449.20"));
        cashLcu.setAmountPaidFc(BigDecimal.ZERO);
        cashLcu.setChangeGivenLcu(new BigDecimal("90.00"));
        cashLcu.setChangeGivenFc(BigDecimal.ZERO);
        when(paymentRepository.findByInvoiceId(500)).thenReturn(new ArrayList<>(List.of(cashLcu, cashFc)));
        when(voidInvoiceRepository.findByInvoiceId(500)).thenReturn(List.of());

        InvoiceResponse response = invoiceService.getInvoice(500, 5, "cashier");

        assertEquals(500, response.id());
        assertEquals("FAC-000001", response.sequentialNumber());
        assertEquals(47, response.orderId());
        assertEquals("M-03", response.tableNumberIdentifier());
        assertEquals(1, response.cashShiftId());
        assertEquals("Carla Cajera", response.cashierName());
        assertEquals(0, new BigDecimal("620.00").compareTo(response.subtotal()));
        assertEquals(0, new BigDecimal("99.20").compareTo(response.taxAmount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(response.igtfAmount()));
        assertEquals(0, new BigDecimal("730.00").compareTo(response.totalAmount()));
        assertEquals(0, new BigDecimal("36.0000").compareTo(response.exchangeRate()));
        // detalles orden id ASC
        assertEquals(601, response.details().get(0).id());
        assertEquals("Pasta Carbonara", response.details().get(0).productName());
        // pagos orden id ASC con etiqueta español
        assertEquals("Efectivo Divisa", response.payments().get(0).paymentMethodLabel());
        assertEquals("Efectivo LCU", response.payments().get(1).paymentMethodLabel());
        // voided derivado de void_invoices (sin nota ⇒ false)
        assertFalse(response.voided());
        assertNull(response.noteSequentialNumber());
    }

    @Test
    @DisplayName("GET factura inexistente responde 404")
    void testGetInvoiceNotFound() {
        when(invoiceRepository.findById(999)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> invoiceService.getInvoice(999, 5, "cashier"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Factura no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("GET lista con filtro orderId inexistente responde 404")
    void testGetInvoicesOrderFilterNotFound() {
        when(customerOrderRepository.findById(999)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> invoiceService.getInvoices(null, 999, 5, "admin"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Comanda no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("GET lista cashier sin filtros devuelve solo facturas de sus turnos")
    void testGetInvoicesCashierImplicitFilter() {
        Invoice own = exampleInvoice();
        CashShift foreign = new CashShift();
        foreign.setId(2);
        User another = new User();
        another.setId(9);
        foreign.setUser(another);
        Invoice foreignInvoice = exampleInvoice();
        foreignInvoice.setId(501);
        foreignInvoice.setSequentialNumber("FAC-000002");
        foreignInvoice.setCashShift(foreign);
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(own, foreignInvoice));
        when(cashShiftRepository.findByUserId(5)).thenReturn(List.of(shift));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        List<InvoiceResponse> responses = invoiceService.getInvoices(null, null, 5, "cashier");

        assertEquals(1, responses.size());
        assertEquals("FAC-000001", responses.get(0).sequentialNumber());
    }
}