package com.simesa.backend.controller;

import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.ExportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ExportController (§9.4), sin MockMvc: delegación de
 * dataset/format/filtros al servicio y respuesta de archivo adjunto con
 * Content-Type y Content-Disposition correctos.
 */
@ExtendWith(MockitoExtension.class)
class ExportControllerTest {

    @Mock
    private ExportService exportService;

    @InjectMocks
    private ExportController exportController;

    @Test
    @DisplayName("GET /exports/{dataset} delega y responde el archivo adjunto CSV")
    void testExportDelegatesCsv() {
        byte[] csv = "contenido".getBytes(StandardCharsets.UTF_8);
        when(exportService.export("sales", "csv", LocalDate.parse("2026-11-01"),
                LocalDate.parse("2026-11-30"), 5, 7))
                .thenReturn(new ExportService.ExportFile(csv, "text/csv;charset=UTF-8",
                        "ventas_20261127_180000.csv"));

        ResponseEntity<byte[]> entity = exportController.export("sales", "csv",
                LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"), 5, 7);

        assertEquals(200, entity.getStatusCode().value());
        assertTrue(entity.getHeaders().getContentType().toString().startsWith("text/csv"));
        assertEquals(StandardCharsets.UTF_8, entity.getHeaders().getContentType().getCharset());
        assertEquals("attachment; filename=\"ventas_20261127_180000.csv\"",
                entity.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertArrayEquals(csv, entity.getBody());
        verify(exportService).export("sales", "csv", LocalDate.parse("2026-11-01"),
                LocalDate.parse("2026-11-30"), 5, 7);
    }

    @Test
    @DisplayName("GET /exports/{dataset} con xlsx responde el Content-Type OOXML")
    void testExportXlsxContentType() {
        byte[] xlsx = new byte[]{1, 2, 3};
        when(exportService.export("voids", "xlsx", null, null, null, null))
                .thenReturn(new ExportService.ExportFile(xlsx,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "anulaciones_20261127_180000.xlsx"));

        ResponseEntity<byte[]> entity = exportController.export("voids", "xlsx", null, null, null, null);

        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                entity.getHeaders().getContentType().toString());
        assertEquals("attachment; filename=\"anulaciones_20261127_180000.xlsx\"",
                entity.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
    }

    @Test
    @DisplayName("GET /exports/{dataset} propaga el 400 de dataset inválido")
    void testExportPropagates400() {
        when(exportService.export("inventory", "csv", null, null, null, null))
                .thenThrow(ApiException.badRequest("El tipo de exportación debe ser sales, purchases o voids"));

        ApiException ex = assertThrows(ApiException.class,
                () -> exportController.export("inventory", "csv", null, null, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El tipo de exportación debe ser sales, purchases o voids", ex.getMessage());
    }
}