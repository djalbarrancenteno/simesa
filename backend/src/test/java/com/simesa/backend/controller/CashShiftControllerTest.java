package com.simesa.backend.controller;

import com.simesa.backend.dto.CashShiftCloseRequest;
import com.simesa.backend.dto.CashShiftCloseResponse;
import com.simesa.backend.dto.CashShiftOpenRequest;
import com.simesa.backend.dto.CashShiftResponse;
import com.simesa.backend.dto.CashShiftSummaryResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.service.CashShiftService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para CashShiftController (§9.4), sin MockMvc. La sesión JWT se
 * simula con SecurityContextHolder (SecurityUtils resuelve el usuario autenticado);
 * el userId/rol SIEMPRE salen del SecurityContext, nunca del body.
 */
@ExtendWith(MockitoExtension.class)
class CashShiftControllerTest {

    @Mock
    private CashShiftService cashShiftService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CashShiftController cashShiftController;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(5);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String username, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(user));
    }

    private CashShiftResponse sampleShiftResponse() {
        return new CashShiftResponse(1, 5, "Carla Cajera", null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, null, CashShiftStatus.OPEN, "Abierto",
                null, null, null, null, null, null, null);
    }

    @Test
    @DisplayName("Apertura de turno responde 201 con userId del SecurityContext")
    void testOpenCashShiftCreated() {
        authenticate("cajero", "cashier");
        CashShiftOpenRequest request = new CashShiftOpenRequest(new BigDecimal("200.00"), null);
        when(cashShiftService.openCashShift(request, 5)).thenReturn(sampleShiftResponse());

        ResponseEntity<CashShiftResponse> entity = cashShiftController.openCashShift(request);

        assertEquals(201, entity.getStatusCode().value());
        verify(cashShiftService).openCashShift(request, 5);
    }

    @Test
    @DisplayName("Apertura sin body usa request vacío (fondos por defecto)")
    void testOpenCashShiftWithoutBody() {
        authenticate("cajero", "cashier");
        CashShiftOpenRequest expected = new CashShiftOpenRequest(null, null);
        when(cashShiftService.openCashShift(expected, 5)).thenReturn(sampleShiftResponse());

        ResponseEntity<CashShiftResponse> entity = cashShiftController.openCashShift(null);

        assertEquals(201, entity.getStatusCode().value());
        verify(cashShiftService).openCashShift(expected, 5);
    }

    @Test
    @DisplayName("Apertura con turno duplicado propaga 409 del servicio")
    void testOpenCashShiftConflictPropagated() {
        authenticate("cajero", "cashier");
        when(cashShiftService.openCashShift(any(com.simesa.backend.dto.CashShiftOpenRequest.class), eq(5)))
                .thenThrow(ApiException.conflict("Ya tiene un turno de caja abierto"));

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftController.openCashShift(new CashShiftOpenRequest(null, null)));

        assertEquals("Ya tiene un turno de caja abierto", ex.getMessage());
    }

    @Test
    @DisplayName("Listado delega filtros userId/status con el rol autenticado")
    void testListCashShiftsDelegatesFilters() {
        authenticate("admin", "admin");
        when(cashShiftService.getCashShifts(5, "admin", 9, CashShiftStatus.CLOSED))
                .thenReturn(List.of(sampleShiftResponse()));

        List<CashShiftResponse> result = cashShiftController.listCashShifts(9, CashShiftStatus.CLOSED);

        assertEquals(1, result.size());
        verify(cashShiftService).getCashShifts(5, "admin", 9, CashShiftStatus.CLOSED);
    }

    @Test
    @DisplayName("GET /active delega en el turno del usuario autenticado")
    void testGetActiveCashShiftDelegates() {
        authenticate("cajero", "cashier");
        when(cashShiftService.getActiveCashShift(5)).thenReturn(sampleShiftResponse());

        CashShiftResponse response = cashShiftController.getActiveCashShift();

        assertEquals(1, response.id());
        verify(cashShiftService).getActiveCashShift(5);
    }

    @Test
    @DisplayName("GET /active sin turno propaga 404")
    void testGetActiveCashShiftNotFound() {
        authenticate("cajero", "cashier");
        when(cashShiftService.getActiveCashShift(5))
                .thenThrow(ApiException.notFound("No tiene un turno de caja abierto"));

        ApiException ex = assertThrows(ApiException.class, () -> cashShiftController.getActiveCashShift());

        assertEquals("No tiene un turno de caja abierto", ex.getMessage());
    }

    @Test
    @DisplayName("GET /{id} delega id + contexto autenticado")
    void testGetCashShiftDelegates() {
        authenticate("cajero", "cashier");
        when(cashShiftService.getCashShift(1, 5, "cashier")).thenReturn(sampleShiftResponse());

        CashShiftResponse response = cashShiftController.getCashShift(1);

        assertEquals(1, response.id());
        verify(cashShiftService).getCashShift(1, 5, "cashier");
    }

    @Test
    @DisplayName("Cierre responde 200 con el acta del servicio")
    void testCloseCashShiftReturnsActa() {
        authenticate("cajero", "cashier");
        CashShiftCloseRequest request = new CashShiftCloseRequest(new BigDecimal("569.00"));
        CashShiftSummaryResponse summary = new CashShiftSummaryResponse(1L, 0L,
                new BigDecimal("730.00"), new BigDecimal("449.20"), new BigDecimal("10.00"),
                new BigDecimal("90.00"), BigDecimal.ZERO, new BigDecimal("10.80"), BigDecimal.ZERO,
                new BigDecimal("570.00"), new BigDecimal("15.00"));
        CashShiftCloseResponse acta = new CashShiftCloseResponse(1, 5, "Carla Cajera", null,
                null, new BigDecimal("200.00"), new BigDecimal("5.00"), new BigDecimal("569.00"),
                CashShiftStatus.CLOSED, "Cerrado", new BigDecimal("570.00"), new BigDecimal("15.00"),
                new BigDecimal("-1.00"), "Faltante", summary, null, null);
        when(cashShiftService.closeCashShift(1, request, 5, "cashier")).thenReturn(acta);

        CashShiftCloseResponse response = cashShiftController.closeCashShift(1, request);

        assertEquals("Faltante", response.differenceLabel());
        assertEquals(0, new BigDecimal("570.00").compareTo(response.expectedCashLcu()));
        verify(cashShiftService).closeCashShift(1, request, 5, "cashier");
    }

    @Test
    @DisplayName("Cierre de turno ajeno propaga 403 del servicio")
    void testCloseCashShiftForbiddenPropagated() {
        authenticate("cajero", "cashier");
        when(cashShiftService.closeCashShift(eq(2), any(com.simesa.backend.dto.CashShiftCloseRequest.class), eq(5), eq("cashier")))
                .thenThrow(ApiException.forbidden("Solo el cajero del turno o un administrador pueden cerrarlo"));

        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftController.closeCashShift(2, new CashShiftCloseRequest(BigDecimal.ONE)));

        assertEquals("Solo el cajero del turno o un administrador pueden cerrarlo", ex.getMessage());
    }

    @Test
    @DisplayName("Sin sesión la apertura responde 401 (Sesión inválida)")
    void testOpenCashShiftWithoutSession() {
        ApiException ex = assertThrows(ApiException.class,
                () -> cashShiftController.openCashShift(new CashShiftOpenRequest(null, null)));

        assertEquals(org.springframework.http.HttpStatus.UNAUTHORIZED, ex.getStatus());
        verifyNoInteractions(cashShiftService);
    }

    private static <T> T any(Class<T> type) {
        return org.mockito.ArgumentMatchers.any(type);
    }

    private static int eq(int value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }

    private static String eq(String value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}