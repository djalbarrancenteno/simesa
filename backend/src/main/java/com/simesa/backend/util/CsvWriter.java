package com.simesa.backend.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Escritor CSV puro y sin estado (RF-33, {@code MODULO6_BACKEND_SPEC.md §4.4}):
 * UTF-8 con BOM ({@code EF BB BF}), separador coma, saltos de línea CRLF y RFC 4180
 * (los campos con coma, comilla, CR o LF se encierran entre comillas dobles y la
 * comilla se escapa como {@code ""}). Decimales con punto: el servicio ya mapea los
 * montos a texto con la escala correspondiente. Sin dependencias externas (AGENTS.md,
 * regla 100% offline/LAN).
 */
public final class CsvWriter {

    private static final char BOM = '﻿';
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
                    writer.write(escape(row.get(column)));
                }
                writer.write(CRLF);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el archivo CSV", e);
        }
        return out.toByteArray();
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