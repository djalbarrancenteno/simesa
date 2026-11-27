package com.simesa.backend.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Escritor XLSX mínimo (Office Open XML, ECMA-376) puro y sin estado (RF-33,
 * {@code MODULO6_BACKEND_SPEC.md §4.4}): ZIP generado con {@code java.util.zip},
 * <b>sin dependencias nuevas</b> (regla 100% offline/LAN de AGENTS.md).
 * <p>
 * Entradas obligatorias: {@code [Content_Types].xml}, {@code _rels/.rels},
 * {@code xl/workbook.xml}, {@code xl/_rels/workbook.xml.rels} y
 * {@code xl/worksheets/sheet1.xml}. Celdas de texto {@code t="inlineStr"} (sin
 * {@code sharedStrings}) y numéricas {@code t="n"}; escape XML de {@code &}, {@code <}
 * y {@code >}; marcas de tiempo de las entradas fijas para generación determinista
 * (misma entrada ⇒ mismos bytes).
 */
public final class XlsxWriter {

    /** Marca de tiempo fija (época) de las entradas del ZIP: determinismo de bytes. */
    private static final long FIXED_ENTRY_TIME = 0L;

    /** Hoja a serializar: nombre, fila de encabezados y filas de datos (texto o números). */
    public record Sheet(String name, List<String> headerRow, List<List<Object>> rows) {
    }

    private XlsxWriter() {
    }

    /** Serializa la hoja a un {@code byte[]} XLSX válido. */
    public static byte[] write(Sheet sheet) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            putEntry(zip, "[Content_Types].xml", contentTypesXml());
            putEntry(zip, "_rels/.rels", rootRelsXml());
            putEntry(zip, "xl/workbook.xml", workbookXml(sheet.name()));
            putEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            putEntry(zip, "xl/worksheets/sheet1.xml", sheetXml(sheet));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el archivo XLSX", e);
        }
        return out.toByteArray();
    }

    private static void putEntry(ZipOutputStream zip, String name, String content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(FIXED_ENTRY_TIME);
        zip.putNextEntry(entry);
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String contentTypesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>";
    }

    private static String rootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
    }

    private static String workbookXml(String sheetName) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + escape(sheetName == null ? "Hoja" : sheetName) + "\" sheetId=\"1\""
                + " r:id=\"rId1\"/></sheets></workbook>";
    }

    private static String workbookRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "</Relationships>";
    }

    private static String sheetXml(Sheet sheet) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetData>");
        int rowIndex = 1;
        if (sheet.headerRow() != null) {
            appendRow(xml, rowIndex++, sheet.headerRow().toArray());
        }
        if (sheet.rows() != null) {
            for (List<Object> row : sheet.rows()) {
                appendRow(xml, rowIndex++, row.toArray());
            }
        }
        xml.append("</sheetData></worksheet>");
        return xml.toString();
    }

    /** Una fila: celdas de texto {@code inlineStr} y numéricas {@code n} (escape XML aplicado). */
    private static void appendRow(StringBuilder xml, int rowNumber, Object[] values) {
        xml.append("<row r=\"").append(rowNumber).append("\">");
        for (int column = 0; column < values.length; column++) {
            String reference = columnRef(column) + rowNumber;
            Object value = values[column];
            if (value == null) {
                continue;
            }
            if (value instanceof Number number) {
                xml.append("<c r=\"").append(reference).append("\" t=\"n\"><v>")
                        .append(numericText(number)).append("</v></c>");
            } else {
                xml.append("<c r=\"").append(reference).append("\" t=\"inlineStr\"><is><t>")
                        .append(escape(String.valueOf(value))).append("</t></is></c>");
            }
        }
        xml.append("</row>");
    }

    /** Texto numérico con punto decimal (los montos ya llegan con la escala del servicio). */
    private static String numericText(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return number.toString();
    }

    /** Referencia de columna 0-basada: A, B, …, Z, AA, AB, … */
    private static String columnRef(int index) {
        StringBuilder ref = new StringBuilder();
        int remaining = index + 1;
        while (remaining > 0) {
            remaining--;
            ref.insert(0, (char) ('A' + remaining % 26));
            remaining /= 26;
        }
        return ref.toString();
    }

    /** Escape XML para nodos de texto y valores de atributo: {@code &}, {@code <}, {@code >}, comillas. */
    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}