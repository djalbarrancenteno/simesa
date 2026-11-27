package com.simesa.backend.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Escritor CSV puro y sin estado (RF-33, {@code MODULO6_BACKEND_SPEC.md §4.4}):
 * UTF-8 con BOM ({@code EF BB BF}), separador coma, saltos de línea CRLF y RFC 4180
 * (los campos con coma, comilla, CR o LF se encierran entre comillas dobles y la
 * comilla se escapa como {@code ""}). Decimales con punto: el servicio ya mapea los
 * montos a texto con la escala correspondiente. Sin dependencias externas (AGENTS.md,
 * regla 100% offline/LAN).
 * <p>
 * <b>Neutralización de inyección de fórmulas (CWE-1236 / OWASP CSV Injection):</b>
 * decisión del supervisor ratificada el 27-11-2026 (hallazgo H-01 de @security,
 * {@code MODULO6_BACKEND_SPEC.md §11.11}). Toda celda de <b>texto</b> cuyo primer
 * carácter sea {@code =}, {@code +}, {@code -}, {@code @} o tabulación se prefija con
 * un apóstrofo ({@code '}) antes del escape RFC 4180, para que Excel/LibreOffice no la
 * interprete como fórmula al reimportar el archivo de auditoría. Las celdas
 * <b>numéricas</b> no se tocan: un valor que parsea como número (p. ej. un negativo
 * legítimo {@code -100.00}) se mantiene numérico.
 */
public final class CsvWriter {

    /** Marca de orden UTF-8 escrita al inicio del archivo: bytes EF BB BF (RFC 4180/Excel). */
    private static final char BOM = '\uFEFF';
    private static final String CRLF = "\r\n";

    private CsvWriter() {
    }

    /**
     * Serializa las filas (la primera es la fila de encabezados, ya incluida por el
     * servicio) a un {@code byte[]} UTF-8 con BOM.
     */
    public static byte[] write(List<List<String>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            writer.write(BOM);
            for (List<String> row : rows) {
                for (int column = 0; column < row.size(); column++) {
                    if (column > 0) {
                        writer.write(',');
                    }
                    writer.write(escape(neutralizeFormula(row.get(column))));
                }
                writer.write(CRLF);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el archivo CSV", e);
        }
        return out.toByteArray();
    }

    /**
     * Prefija con apóstrofo las celdas de texto que Excel/LibreOffice podrían interpretar
     * como fórmula (CWE-1236). Las numéricas (p. ej. {@code -100.00}) se mantienen intactas.
     */
    private static String neutralizeFormula(String field) {
        String value = field == null ? "" : field;
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        boolean risky = first == '=' || first == '+' || first == '-' || first == '@' || first == '\t';
        if (!risky || isNumeric(value)) {
            return value;
        }
        return "'" + value;
    }

    /** {@code true} si el valor parsea como número decimal (se deja numérico, sin prefijo). */
    private static boolean isNumeric(String value) {
        try {
            new BigDecimal(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** RFC 4180: entrecomilla el campo si contiene coma, comilla, CR o LF; {@code ""} para nulos. */
    private static String escape(String field) {
        String value = field == null ? "" : field;
        boolean needsQuoting = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0;
        if (!needsQuoting) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}