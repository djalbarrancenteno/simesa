package com.simesa.backend.controller;

import com.simesa.backend.dto.CashBalanceReportResponse;
import com.simesa.backend.dto.CashBalanceTotalsResponse;
import com.simesa.backend.dto.OperationsReportResponse;
import com.simesa.backend.dto.PurchasesTotalsResponse;
import com.simesa.backend.dto.SalesTotalsResponse;
import com.simesa.backend.dto.VoidsTotalsResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.ReportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para ReportController (§9.4), sin MockMvc: delegación de los
 * filtros from/to/userId/cashShiftId al servicio en ambos GET y propagación de las
 * ApiException con su estado HTTP (400/404). El RBAC admin-only lo aplica
 * {@code @PreAuthorize} en el arranque real (sin contexto Spring aquí).
 */
@ExtendWith(MockitoExtension.class)
class ReportControllerTest {

    private static final LocalDate FROM = LocalDate.parse("2026-11-01");
    private static final LocalDate TO = LocalDate.parse("2026-11-30");

    @Mock
    private ReportService reportService;

    @InjectMocks
    private ReportController reportController;

    private CashBalanceReportResponse sampleBalance() {
        return new CashBalanceReportResponse(FROM.toString(), TO.toString(), 5, 7, 0,
                new CashBalanceTotalsResponse(0, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        null, null), List.of());
    }

    private OperationsReportResponse sampleOperations() {
        return new OperationsReportResponse(FROM.toString(), TO.toString(), null, null,
                new SalesTotalsResponse(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
                new VoidsTotalsResponse(0, BigDecimal.ZERO, 0, 0), List.of(),
                new PurchasesTotalsResponse(0, BigDecimal.ZERO));
    }

    @Test
    @DisplayName("GET /cash-balance delega los cuatro filtros al servicio")
    void testCashBalanceDelegatesAllFilters() {
        when(reportService.getCashBalanceReport(FROM, TO, 5, 7)).thenReturn(sampleBalance());

        CashBalanceReportResponse response = reportController.getCashBalanceReport(FROM, TO, 5, 7);

        assertSame(sampleBalance().totals().getClass(), response.totals().getClass());
        verify(reportService).getCashBalanceReport(FROM, TO, 5, 7);
    }

    @Test
    @DisplayName("GET /cash-balance sin filtros delega con nulos")
    void testCashBalanceDelegatesNullFilters() {
        CashBalanceReportResponse withoutFilters = new CashBalanceReportResponse(null, null, null, null, 0,
                sampleBalance().totals(), List.of());
        when(reportService.getCashBalanceReport(null, null, null, null)).thenReturn(withoutFilters);

        CashBalanceReportResponse response = reportController.getCashBalanceReport(null, null, null, null);

        assertNull(response.userId());
        assertNull(response.cashShiftId());
        verify(reportService).getCashBalanceReport(isNull(), isNull(), isNull(), isNull());
    }

    @Test
    @DisplayName("GET /cash-balance propaga el 404 con su literal")
    void testCashBalancePropagates404() {
        when(reportService.getCashBalanceReport(null, null, null, 99))
                .thenThrow(ApiException.notFound("Turno de caja no encontrado"));

        ApiException ex = assertThrows(ApiException.class,
                () -> reportController.getCashBalanceReport(null, null, null, 99));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Turno de caja no encontrado", ex.getMessage());
    }

    @Test
    @DisplayName("GET /operations delega los filtros al servicio")
    void testOperationsDelegates() {
        when(reportService.getOperationsReport(FROM, TO, 5, 7)).thenReturn(sampleOperations());

        OperationsReportResponse response = reportController.getOperationsReport(FROM, TO, 5, 7);

        assertEquals(FROM.toString(), response.from());
        verify(reportService).getOperationsReport(FROM, TO, 5, 7);
    }

    @Test
    @DisplayName("GET /operations propaga el 400 con su literal")
    void testOperationsPropagates400() {
        when(reportService.getOperationsReport(FROM, TO, null, null))
                .thenThrow(ApiException.badRequest("El rango de fechas no es válido"));

        ApiException ex = assertThrows(ApiException.class,
                () -> reportController.getOperationsReport(FROM, TO, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("El rango de fechas no es válido", ex.getMessage());
    }
}