package com.simesa.backend.service;

import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.model.User;
import com.simesa.backend.model.VoidInvoice;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.InventoryAction;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.InvoiceRepository;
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

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ExportService (§9.2, EXP-01..EXP-14), Mockito puro sin
 * contexto Spring. Verifica el formato CSV congelado (BOM, CRLF, RFC 4180, decimales
 * con punto), el XLSX mínimo OOXML (java.util.zip), los nombres de archivo
 * {@code <dataset-es>_<UTCyyyyMMdd_HHmmss>.<ext>} y las validaciones de §4.4.
 */
@ExtendWith(MockitoExtension.class)
class ExportServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private PurchaseInvoiceRepository purchaseInvoiceRepository;

    @Mock
    private VoidInvoiceRepository voidInvoiceRepository;

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ExportService exportService;

    private User user(Integer id, String fullName) {
        User user = new User();
        user.setId(id);
        user.setFullName(fullName);
        user.setRole(new Role("admin", "Administrador"));
        return user;
    }

    private Invoice invoice(Integer id, Integer userId, Integer shiftId, String emissionAt,
                            String total, String clientName) {
        User cashier = user(userId, "Carla Cajera");
        CashShift shift = new CashShift();
        shift.setId(shiftId);
        shift.setUser(cashier);
        shift.setOpenedAt(OffsetDateTime.ofInstant(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC));
        shift.setStatus(CashShiftStatus.OPEN);
        CustomerOrder order = new CustomerOrder();
        order.setId(70 + id);
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setCashShift(shift);
        invoice.setOrder(order);
        invoice.setSequentialNumber("FAC-%06d".formatted(id));
        invoice.setEmissionDate(OffsetDateTime.ofInstant(Instant.parse(emissionAt), ZoneOffset.UTC));
        invoice.setSubtotal(new BigDecimal("620.00"));
        invoice.setTaxAmount(new BigDecimal("99.20"));
        invoice.setIgtfAmount(new BigDecimal("0.00"));
        invoice.setTotalAmount(new BigDecimal(total));
        invoice.setExchangeRate(new BigDecimal("36.0000"));
        invoice.setClientName(clientName);
        invoice.setClientTaxId("V-12345678");
        return invoice;
    }

    private VoidInvoice note(Integer id, Invoice invoice, Integer authorId, String createdAt,
                             InventoryAction action, String number) {
        VoidInvoice note = new VoidInvoice();
        note.setId(id);
        note.setInvoice(invoice);
        note.setUser(user(authorId, "Admin General"));
        note.setCreatedAt(OffsetDateTime.ofInstant(Instant.parse(createdAt), ZoneOffset.UTC));
        note.setInventoryAction(action);
        note.setSequentialNumber(number);
        note.setReason("Error de emisión");
        return note;
    }

    private PurchaseInvoice purchase(Integer id, String number, LocalDate emission, String total) {
        Supplier supplier = new Supplier();
        supplier.setId(9);
        supplier.setTaxId("J-12345678");
        supplier.setName("Alimentos SA");
        PurchaseInvoice purchase = new PurchaseInvoice();
        purchase.setId(id);
        purchase.setSupplier(supplier);
        purchase.setInvoiceNumber(number);
        purchase.setEmissionDate(emission);
        purchase.setTotalAmount(new BigDecimal(total));
        purchase.setUser(user(7, "Admin Compras"));
        return purchase;
    }

    private String decodeCsv(byte[] content) {
        assertEquals(0xEF, content[0] & 0xFF);
        assertEquals(0xBB, content[1] & 0xFF);
        assertEquals(0xBF, content[2] & 0xFF);
        return new String(content, StandardCharsets.UTF_8);
    }

    private List<String> xlsxEntries(byte[] content, Map<String, String> parts) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
                parts.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return names;
    }

    // ------------------------------------------------------------------
    // EXP-01..EXP-03: CSV de ventas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-01: sales CSV con BOM, encabezados en español, CRLF y orden ASC")
    void testExp01SalesCsvFormat() {
        Invoice older = invoice(2, 5, 1, "2026-11-10T09:00:00Z", "730.00", "Ana");
        Invoice newer = invoice(1, 5, 1, "2026-11-15T14:00:00Z", "730.00", "Ana");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(newer, older));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        ExportService.ExportFile file = exportService.export("sales", "csv", null, null, null, null);
        String text = decodeCsv(file.content());

        assertTrue(text.startsWith("\uFEFF" + "Correlativo,FechaEmision,ComandaId,TurnoId,Cajero,Cliente,"
                + "RifCliente,Subtotal,IVA,IGTF,Total,TasaCambio,Anulada,NotaAnulacion\r\n"));
        assertTrue(text.contains("\r\n"));
        assertFalse(text.contains("\n\r"));
        // Decimales con punto: 2 para dinero, 4 para la tasa.
        assertTrue(text.contains("620.00"));
        assertTrue(text.contains("36.0000"));
        // Orden cronológico ASC por fecha (FAC-000002 es la más antigua).
        assertTrue(text.indexOf("FAC-000002") < text.indexOf("FAC-000001"));
        assertTrue(text.contains(",N,"));
    }

    @Test
    @DisplayName("EXP-02: RFC 4180 — campo con coma y comillas se entrecomilla y escapa")
    void testExp02CsvQuoting() {
        Invoice quoted = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "730.00", "María, \"Ana\"");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(quoted));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        String text = decodeCsv(exportService.export("sales", "csv", null, null, null, null).content());

        assertTrue(text.contains("\"María, \"\"Ana\"\"\""));
    }

    @Test
    @DisplayName("EXP-03: el dataset ventas incluye las anuladas con marca S y nota ANU")
    void testExp03SalesIncludeVoided() {
        Invoice voided = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "116.00", "Ana");
        VoidInvoice note = note(1, voided, 9, "2026-11-11T12:00:00Z", InventoryAction.REINTEGRATE, "ANU-000001");
        Invoice valid = invoice(2, 5, 1, "2026-11-12T09:00:00Z", "730.00", "Ana");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(valid, voided));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of(note));

        String text = decodeCsv(exportService.export("sales", "csv", null, null, null, null).content());

        assertTrue(text.contains(",S,ANU-000001"));
        assertTrue(text.contains("FAC-000002"));
    }

    // ------------------------------------------------------------------
    // EXP-04..EXP-05: CSV de compras y anulaciones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-04: compras CSV con columnas §4.4, proveedor y registrador resueltos")
    void testExp04PurchasesCsv() {
        when(purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc())
                .thenReturn(List.of(purchase(1, "F-0001", LocalDate.parse("2026-11-05"), "1500.50")));

        String text = decodeCsv(exportService.export("purchases", "csv", null, null, null, null).content());

        assertTrue(text.startsWith("\uFEFF" + "NumeroFactura,FechaEmision,Proveedor,RifProveedor,Total,RegistradoPor\r\n"));
        assertTrue(text.contains("F-0001,2026-11-05,Alimentos SA,J-12345678,1500.50,Admin Compras"));
    }

    @Test
    @DisplayName("EXP-05: anulaciones CSV con AccionInventario como código inglés")
    void testExp05VoidsCsv() {
        Invoice voided = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "116.00", "Ana");
        VoidInvoice reintegrated = note(1, voided, 9, "2026-11-11T12:00:00Z",
                InventoryAction.REINTEGRATE, "ANU-000001");
        Invoice wasted = invoice(2, 5, 1, "2026-11-12T09:00:00Z", "730.00", "Ana");
        VoidInvoice waste = note(2, wasted, 9, "2026-11-13T12:00:00Z", InventoryAction.WASTE, "ANU-000002");
        when(voidInvoiceRepository.findAll()).thenReturn(List.of(waste, reintegrated));

        String text = decodeCsv(exportService.export("voids", "csv", null, null, null, null).content());

        assertTrue(text.startsWith("\uFEFF" + "NotaAnulacion,FechaAnulacion,FacturaAnulada,TotalFactura,"
                + "Motivo,AccionInventario,AutorizadoPor\r\n"));
        assertTrue(text.contains(",REINTEGRATE,"));
        assertTrue(text.contains(",WASTE,"));
        assertTrue(text.contains("ANU-000001"));
        assertTrue(text.contains("2026-11-11T12:00:00Z"));
    }

    // ------------------------------------------------------------------
    // EXP-06..EXP-07: XLSX mínimo OOXML
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-06: sales XLSX es un ZIP válido con las 5 entradas obligatorias")
    void testExp06SalesXlsxStructure() throws Exception {
        Invoice example = invoice(1, 5, 1, "2026-11-15T14:00:00Z", "730.00", "Ana");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(example));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        byte[] content = exportService.export("sales", "xlsx", null, null, null, null).content();
        Map<String, String> parts = new java.util.HashMap<>();
        List<String> entries = xlsxEntries(content, parts);

        assertTrue(entries.contains("[Content_Types].xml"));
        assertTrue(entries.contains("_rels/.rels"));
        assertTrue(entries.contains("xl/workbook.xml"));
        assertTrue(entries.contains("xl/_rels/workbook.xml.rels"));
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"));
        String sheet = parts.get("xl/worksheets/sheet1.xml");
        assertTrue(sheet.contains("Correlativo"));
        assertTrue(sheet.contains("FAC-000001"));
        assertTrue(parts.get("xl/workbook.xml").contains("name=\"Ventas\""));
    }

    @Test
    @DisplayName("EXP-07: celdas XLSX — texto inlineStr con escape XML y números t=\"n\"")
    void testExp07XlsxCells() throws Exception {
        Invoice escaped = invoice(1, 5, 1, "2026-11-15T14:00:00Z", "730.00", "A&B<T>");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(escaped));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        byte[] content = exportService.export("sales", "xlsx", null, null, null, null).content();
        Map<String, String> parts = new java.util.HashMap<>();
        xlsxEntries(content, parts);
        String sheet = parts.get("xl/worksheets/sheet1.xml");

        assertTrue(sheet.contains("A&amp;B&lt;T&gt;"));
        assertTrue(sheet.contains("<c r=\"A2\" t=\"inlineStr\">"));
        assertTrue(sheet.contains("<c r=\"H2\" t=\"n\"><v>620.00</v></c>"));
    }

    // ------------------------------------------------------------------
    // EXP-08..EXP-12: filenames y validaciones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-08: filenames ventas_/compras_/anulaciones_ con timestamp UTC")
    void testExp08Filenames() {
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of());
        when(purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of());
        when(voidInvoiceRepository.findAll()).thenReturn(List.of());

        assertEquals(true, exportService.export("sales", "csv", null, null, null, null)
                .filename().matches("ventas_\\d{8}_\\d{6}\\.csv"));
        assertEquals(true, exportService.export("purchases", "csv", null, null, null, null)
                .filename().matches("compras_\\d{8}_\\d{6}\\.csv"));
        assertEquals(true, exportService.export("voids", "xlsx", null, null, null, null)
                .filename().matches("anulaciones_\\d{8}_\\d{6}\\.xlsx"));
    }

    @Test
    @DisplayName("EXP-09: format ausente o vacío usa el default csv")
    void testExp09DefaultFormat() {
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of());
        assertEquals("text/csv;charset=UTF-8",
                exportService.export("sales", null, null, null, null, null).contentType());
        assertEquals("text/csv;charset=UTF-8",
                exportService.export("sales", "", null, null, null, null).contentType());
    }

    @Test
    @DisplayName("EXP-10: format inválido responde 400 con el literal")
    void testExp10InvalidFormat() {
        ApiException ex = assertThrows(ApiException.class,
                () -> exportService.export("sales", "pdf", null, null, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El formato de exportación debe ser csv o xlsx", ex.getMessage());
    }

    @Test
    @DisplayName("EXP-11: dataset inválido responde 400 con el literal")
    void testExp11InvalidDataset() {
        ApiException ex = assertThrows(ApiException.class,
                () -> exportService.export("inventory", "csv", null, null, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El tipo de exportación debe ser sales, purchases o voids", ex.getMessage());
    }

    @Test
    @DisplayName("EXP-12: from > to responde 400 con el literal del rango")
    void testExp12InvalidRange() {
        ApiException ex = assertThrows(ApiException.class, () -> exportService.export("sales", "csv",
                LocalDate.parse("2026-11-30"), LocalDate.parse("2026-11-01"), null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El rango de fechas no es válido", ex.getMessage());
    }

    // ------------------------------------------------------------------
    // EXP-13..EXP-14: filtros por dataset y Content-Types
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-13: userId/cashShiftId filtran ventas y anulaciones; compras los ignora")
    void testExp13FiltersPerDataset() {
        when(userRepository.existsById(5)).thenReturn(true);
        when(cashShiftRepository.existsById(1)).thenReturn(true);
        // Ventas: dos facturas de cajeros/turnos distintos, solo la del cajero 5/turno 1.
        Invoice otherUser = invoice(1, 7, 2, "2026-11-11T09:00:00Z", "730.00", "Ana");
        Invoice target = invoice(2, 5, 1, "2026-11-10T09:00:00Z", "730.00", "Ana");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc())
                .thenReturn(List.of(otherUser, target));
        // Anulaciones: notas de turnos distintos, mismo autorizador (id 5).
        Invoice voidedOther = invoice(3, 7, 2, "2026-11-11T09:00:00Z", "730.00", "Ana");
        Invoice voidedTarget = invoice(4, 5, 1, "2026-11-12T09:00:00Z", "730.00", "Ana");
        VoidInvoice noteOther = note(11, voidedOther, 5, "2026-11-13T12:00:00Z",
                InventoryAction.WASTE, "ANU-000002");
        VoidInvoice noteTarget = note(12, voidedTarget, 5, "2026-11-14T12:00:00Z",
                InventoryAction.WASTE, "ANU-000001");
        when(voidInvoiceRepository.findAll()).thenReturn(List.of(noteOther, noteTarget));
        // Compras: el filtro de cajero/turno no aplica (§11.7).
        when(purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc())
                .thenReturn(List.of(purchase(1, "F-0001", LocalDate.parse("2026-11-05"), "100.00"),
                        purchase(2, "F-0002", LocalDate.parse("2026-11-06"), "200.00")));

        String sales = decodeCsv(exportService.export("sales", "csv", null, null, 5, 1).content());
        assertTrue(sales.contains("FAC-000002"));
        assertFalse(sales.contains("FAC-000001"));

        String voids = decodeCsv(exportService.export("voids", "csv", null, null, 5, 1).content());
        assertTrue(voids.contains("ANU-000001"));
        assertFalse(voids.contains("ANU-000002"));

        String purchases = decodeCsv(exportService.export("purchases", "csv", null, null, 5, 1).content());
        assertTrue(purchases.contains("F-0001"));
        assertTrue(purchases.contains("F-0002"));
    }

    @Test
    @DisplayName("EXP-14: Content-Types text/csv;charset=UTF-8 y OOXML")
    void testExp14ContentTypes() {
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of());
        assertEquals("text/csv;charset=UTF-8",
                exportService.export("sales", "csv", null, null, null, null).contentType());
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                exportService.export("sales", "xlsx", null, null, null, null).contentType());
    }

    // ------------------------------------------------------------------
    // EXP-15..EXP-17: neutralización de inyección de fórmulas CSV (CWE-1236, §11.11)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("EXP-15: cliente =HYPERLINK(...) se prefija con apóstrofo y queda entrecomillado")
    void testExp15FormulaInjectionNeutralized() {
        Invoice injected = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "730.00", "=HYPERLINK(\"x\",\"y\")");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(injected));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        String text = decodeCsv(exportService.export("sales", "csv", null, null, null, null).content());

        // Celda neutralizada ('=…) y entrecomillada con escape RFC 4180 de las comillas.
        assertTrue(text.contains("\"'=HYPERLINK(\"\"x\"\",\"\"y\"\")\""));
        assertFalse(text.contains(",=HYPERLINK"));
    }

    @Test
    @DisplayName("EXP-16: motivo que inicia con @ o - se prefija con apóstrofo")
    void testExp16AtAndDashReasonsNeutralized() {
        Invoice voided = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "116.00", "Ana");
        VoidInvoice atNote = note(1, voided, 9, "2026-11-11T12:00:00Z",
                InventoryAction.REINTEGRATE, "ANU-000001");
        atNote.setReason("@riesgo detectado");
        Invoice voided2 = invoice(2, 5, 1, "2026-11-12T09:00:00Z", "730.00", "Ana");
        VoidInvoice dashNote = note(2, voided2, 9, "2026-11-13T12:00:00Z",
                InventoryAction.WASTE, "ANU-000002");
        dashNote.setReason("-devolución total");
        when(voidInvoiceRepository.findAll()).thenReturn(List.of(atNote, dashNote));

        String text = decodeCsv(exportService.export("voids", "csv", null, null, null, null).content());

        assertTrue(text.contains(",'@riesgo detectado,"));
        assertTrue(text.contains(",'-devolución total,"));
        assertFalse(text.contains(",@riesgo"));
        assertFalse(text.contains(",-devolución"));
    }

    @Test
    @DisplayName("EXP-17: valores normales y numéricos sin prefijo (regresión EXP-01/EXP-02)")
    void testExp17NormalValuesUntouched() {
        Invoice normal = invoice(1, 5, 1, "2026-11-10T09:00:00Z", "730.00", "Ana");
        Invoice quoted = invoice(2, 5, 1, "2026-11-11T09:00:00Z", "730.00", "María, \"Ana\"");
        when(invoiceRepository.findAllByOrderByEmissionDateDescIdDesc()).thenReturn(List.of(normal, quoted));
        when(voidInvoiceRepository.findByInvoiceIdIn(anyList())).thenReturn(List.of());

        String text = decodeCsv(exportService.export("sales", "csv", null, null, null, null).content());

        assertTrue(text.contains(",Ana,"));
        assertFalse(text.contains(",'Ana"));
        assertTrue(text.contains(",620.00,"));
        assertFalse(text.contains(",'620.00"));
        // Regresión EXP-02: el entrecomillado RFC 4180 de campos con coma/comillas no cambia.
        assertTrue(text.contains("\"María, \"\"Ana\"\"\""));
    }}
