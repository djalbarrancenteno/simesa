package com.simesa.backend.service;

import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.VoidInvoice;
import com.simesa.backend.repository.CashShiftRepository;
import com.simesa.backend.repository.InvoiceRepository;
import com.simesa.backend.repository.PurchaseInvoiceRepository;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.repository.VoidInvoiceRepository;
import com.simesa.backend.util.CsvWriter;
import com.simesa.backend.util.XlsxWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Exportación de datos transaccionales para auditoría externa del Módulo 6
 * (RF-33, CH-M06-04; {@code MODULO6_BACKEND_SPEC.md §4.4}).
 * <p>
 * Datasets: {@code sales} (ventas, incluidas las anuladas con marca, §11.6),
 * {@code purchases} (compras) y {@code voids} (anulaciones). Formatos congelados:
 * CSV UTF-8 con BOM / CRLF / RFC 4180 y XLSX mínimo OOXML (§11.4), ambos sin
 * dependencias nuevas. Los datos se leen sellados (RN-02/RN-03/RN-07); orden
 * cronológico ASC por fecha con desempate id ASC (§11.8). Solo lectura.
 */
@Service
public class ExportService {

    /** Encabezados en español congelados de §4.4. */
    private static final List<String> SALES_HEADER = List.of("Correlativo", "FechaEmision", "ComandaId",
            "TurnoId", "Cajero", "Cliente", "RifCliente", "Subtotal", "IVA", "IGTF", "Total",
            "TasaCambio", "Anulada", "NotaAnulacion");
    private static final List<String> PURCHASES_HEADER = List.of("NumeroFactura", "FechaEmision",
            "Proveedor", "RifProveedor", "Total", "RegistradoPor");
    private static final List<String> VOIDS_HEADER = List.of("NotaAnulacion", "FechaAnulacion",
            "FacturaAnulada", "TotalFactura", "Motivo", "AccionInventario", "AutorizadoPor");

    private static final DateTimeFormatter UTC_TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter
            .ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC);
    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final InvoiceRepository invoiceRepository;
    private final PurchaseInvoiceRepository purchaseInvoiceRepository;
    private final VoidInvoiceRepository voidInvoiceRepository;
    private final CashShiftRepository cashShiftRepository;
    private final UserRepository userRepository;

    public ExportService(InvoiceRepository invoiceRepository,
                         PurchaseInvoiceRepository purchaseInvoiceRepository,
                         VoidInvoiceRepository voidInvoiceRepository,
                         CashShiftRepository cashShiftRepository,
                         UserRepository userRepository) {
        this.invoiceRepository = invoiceRepository;
        this.purchaseInvoiceRepository = purchaseInvoiceRepository;
        this.voidInvoiceRepository = voidInvoiceRepository;
        this.cashShiftRepository = cashShiftRepository;
        this.userRepository = userRepository;
    }

    /** Archivo exportado: contenido, tipo MIME y nombre para Content-Disposition. */
    public record ExportFile(byte[] content, String contentType, String filename) {
    }

    /**
     * Exporta el dataset pedido con las validaciones en orden de §4.4: dataset →
     * format → rango → turno → cajero. {@code format} vacío o ausente ⇒ {@code csv}.
     */
    @Transactional(readOnly = true)
    public ExportFile export(String dataset, String format, LocalDate from, LocalDate to,
                             Integer userId, Integer cashShiftId) {
        String normalizedDataset = dataset == null ? "" : dataset;
        String datasetEs;
        List<String> header;
        switch (normalizedDataset) {
            case "sales" -> { datasetEs = "ventas"; header = SALES_HEADER; }
            case "purchases" -> { datasetEs = "compras"; header = PURCHASES_HEADER; }
            case "voids" -> { datasetEs = "anulaciones"; header = VOIDS_HEADER; }
            default -> throw ApiException.badRequest("El tipo de exportación debe ser sales, purchases o voids");
        }
        String normalizedFormat = (format == null || format.isBlank()) ? "csv" : format;
        boolean xlsx;
        switch (normalizedFormat) {
            case "csv" -> xlsx = false;
            case "xlsx" -> xlsx = true;
            default -> throw ApiException.badRequest("El formato de exportación debe ser csv o xlsx");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("El rango de fechas no es válido");
        }
        if (cashShiftId != null && !cashShiftRepository.existsById(cashShiftId)) {
            throw ApiException.notFound("Turno de caja no encontrado");
        }
        if (userId != null && !userRepository.existsById(userId)) {
            throw ApiException.notFound("Usuario no encontrado");
        }

        List<List<Object>> typedRows = switch (normalizedDataset) {
            case "sales" -> salesRows(from, to, userId, cashShiftId);
            case "purchases" -> purchasesRows(from, to);
            default -> voidsRows(from, to, userId, cashShiftId);
        };

        String filename = datasetEs + "_" + FILE_STAMP.format(Instant.now())
                + "." + (xlsx ? "xlsx" : "csv");
        byte[] content;
        if (xlsx) {
            String sheetName = switch (normalizedDataset) {
                case "sales" -> "Ventas";
                case "purchases" -> "Compras";
                default -> "Anulaciones";
            };
            content = XlsxWriter.write(new XlsxWriter.Sheet(sheetName, header, typedRows));
        } else {
            List<List<String>> csvRows = new ArrayList<>();
            csvRows.add(header);
            for (List<Object> row : typedRows) {
                List<String> textRow = new ArrayList<>();
                for (Object value : row) {
                    textRow.add(csvCell(value));
                }
                csvRows.add(textRow);
            }
            content = CsvWriter.write(csvRows);
        }
        return new ExportFile(content, xlsx ? XLSX_CONTENT_TYPE : "text/csv;charset=UTF-8", filename);
    }

    // -------------------------------------------------------------------------
    // Mapeo de entidades a filas (una fila por registro, §4.4)
    // -------------------------------------------------------------------------

    /**
     * Ventas: una fila POR FACTURA, incluidas las anuladas con marca {@code S} y su
     * nota {@code ANU-NNNNNN} (§11.6); fecha de corte sobre {@code emission_date}.
     */
    private List<List<Object>> salesRows(LocalDate from, LocalDate to, Integer userId, Integer cashShiftId) {
        Instant fromInstant = startOfDay(from);
        Instant toInstant = endOfDay(to);
        List<Invoice> invoices = new ArrayList<>();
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
            invoices.add(invoice);
        }
        invoices.sort(Comparator
                .comparing((Invoice invoice) -> invoice.getEmissionDate() == null
                        ? Instant.EPOCH
                        : invoice.getEmissionDate().toInstant())
                .thenComparing(Invoice::getId));

        Map<Integer, VoidInvoice> notesByInvoice = new HashMap<>();
        if (!invoices.isEmpty()) {
            List<Integer> invoiceIds = new ArrayList<>();
            for (Invoice invoice : invoices) {
                invoiceIds.add(invoice.getId());
            }
            for (VoidInvoice note : voidInvoiceRepository.findByInvoiceIdIn(invoiceIds)) {
                if (note.getInvoice() != null) {
                    notesByInvoice.put(note.getInvoice().getId(), note);
                }
            }
        }

        List<List<Object>> rows = new ArrayList<>();
        for (Invoice invoice : invoices) {
            VoidInvoice note = notesByInvoice.get(invoice.getId());
            boolean voided = note != null;
            CashShift shift = invoice.getCashShift();
            rows.add(List.of(
                    invoice.getSequentialNumber(),
                    formatUtc(invoice.getEmissionDate()),
                    invoice.getOrder() != null ? invoice.getOrder().getId() : null,
                    shift != null ? shift.getId() : null,
                    shift != null && shift.getUser() != null ? shift.getUser().getFullName() : null,
                    invoice.getClientName(),
                    invoice.getClientTaxId(),
                    money(invoice.getSubtotal(), 2),
                    money(invoice.getTaxAmount(), 2),
                    money(invoice.getIgtfAmount(), 2),
                    money(invoice.getTotalAmount(), 2),
                    money(invoice.getExchangeRate(), 4),
                    voided ? "S" : "N",
                    voided ? note.getSequentialNumber() : ""));
        }
        return rows;
    }

    /** Compras: proveedor y registrador resueltos; fecha de corte LocalDate inclusiva. */
    private List<List<Object>> purchasesRows(LocalDate from, LocalDate to) {
        List<PurchaseInvoice> purchases = new ArrayList<>();
        for (PurchaseInvoice purchase : purchaseInvoiceRepository.findAllByOrderByEmissionDateDescIdDesc()) {
            if (purchase.getEmissionDate() == null) {
                continue;
            }
            if (from != null && purchase.getEmissionDate().isBefore(from)) {
                continue;
            }
            if (to != null && purchase.getEmissionDate().isAfter(to)) {
                continue;
            }
            purchases.add(purchase);
        }
        purchases.sort(Comparator
                .comparing(PurchaseInvoice::getEmissionDate)
                .thenComparing(PurchaseInvoice::getId));

        List<List<Object>> rows = new ArrayList<>();
        for (PurchaseInvoice purchase : purchases) {
            rows.add(List.of(
                    purchase.getInvoiceNumber(),
                    purchase.getEmissionDate().toString(),
                    purchase.getSupplier() != null ? purchase.getSupplier().getName() : null,
                    purchase.getSupplier() != null ? purchase.getSupplier().getTaxId() : null,
                    money(purchase.getTotalAmount(), 2),
                    purchase.getUser() != null ? purchase.getUser().getFullName() : null));
        }
        return rows;
    }

    /**
     * Anulaciones: una fila por nota {@code ANU-}; fecha de corte sobre
     * {@code void_invoices.created_at}; {@code userId} = admin autorizador y
     * {@code cashShiftId} = turno de la factura anulada (§4.4); la acción de
     * inventario viaja como código inglés (§11.9).
     */
    private List<List<Object>> voidsRows(LocalDate from, LocalDate to, Integer userId, Integer cashShiftId) {
        Instant fromInstant = startOfDay(from);
        Instant toInstant = endOfDay(to);
        List<VoidInvoice> notes = new ArrayList<>();
        for (VoidInvoice note : voidInvoiceRepository.findAll()) {
            Instant createdAt = note.getCreatedAt() == null ? null : note.getCreatedAt().toInstant();
            if (fromInstant != null && (createdAt == null || createdAt.isBefore(fromInstant))) {
                continue;
            }
            if (toInstant != null && (createdAt == null || createdAt.isAfter(toInstant))) {
                continue;
            }
            if (userId != null && (note.getUser() == null || !userId.equals(note.getUser().getId()))) {
                continue;
            }
            if (cashShiftId != null && (note.getInvoice() == null || note.getInvoice().getCashShift() == null
                    || !cashShiftId.equals(note.getInvoice().getCashShift().getId()))) {
                continue;
            }
            notes.add(note);
        }
        notes.sort(Comparator
                .comparing((VoidInvoice note) -> note.getCreatedAt() == null ? Instant.EPOCH : note.getCreatedAt().toInstant())
                .thenComparing(VoidInvoice::getId));

        List<List<Object>> rows = new ArrayList<>();
        for (VoidInvoice note : notes) {
            Invoice invoice = note.getInvoice();
            rows.add(List.of(
                    note.getSequentialNumber(),
                    formatUtc(note.getCreatedAt()),
                    invoice != null ? invoice.getSequentialNumber() : null,
                    invoice != null ? money(invoice.getTotalAmount(), 2) : null,
                    note.getReason(),
                    note.getInventoryAction() != null ? note.getInventoryAction().getCode() : null,
                    note.getUser() != null ? note.getUser().getFullName() : null));
        }
        return rows;
    }

    // -------------------------------------------------------------------------
    // Ayudantes de formato (§3.3 / §4.4)
    // -------------------------------------------------------------------------

    /** Conversión de celda tipada a texto CSV: dinero con punto, nulos vacíos. */
    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return String.valueOf(value);
    }

    /** Límite inferior inclusivo: {@code from T00:00:00Z}. */
    private Instant startOfDay(LocalDate from) {
        return from != null ? from.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
    }

    /** Límite superior inclusivo: {@code to T23:59:59.999999999Z}. */
    private Instant endOfDay(LocalDate to) {
        return to != null ? to.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC).toInstant() : null;
    }

    /** Fecha/hora ISO-8601 UTC; {@code null} se conserva. */
    private String formatUtc(java.time.OffsetDateTime timestamp) {
        return timestamp == null ? null : UTC_TIMESTAMP.format(timestamp.toInstant());
    }

    /** Montos escala 2 / tasa escala 4, HALF_UP; {@code null} ⇒ 0.00 (igual M5 §11.25). */
    private BigDecimal money(BigDecimal value, int scale) {
        BigDecimal base = value == null ? BigDecimal.ZERO : value;
        return base.setScale(scale, RoundingMode.HALF_UP);
    }
}