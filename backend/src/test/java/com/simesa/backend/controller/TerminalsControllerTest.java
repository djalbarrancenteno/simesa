package com.simesa.backend.controller;

import com.simesa.backend.dto.AuthorizationRequest;
import com.simesa.backend.dto.CreateTerminalRequest;
import com.simesa.backend.dto.TerminalResponse;
import com.simesa.backend.dto.UpdateTerminalRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.TerminalService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para TerminalsController (CH-M01-06, RF-04), Mockito puro.
 * <p>
 * La verificación en runtime de los @PreAuthorize es responsabilidad de
 * @security (doctrina M3 §9.2); aquí se comprueba estáticamente que:
 * <ul>
 *   <li>la gestión (listar/crear/editar/autorizar) es exclusiva de admin,</li>
 *   <li>el latido {@code POST /{code}/heartbeat} solo exige autenticación
 *       (cualquier dispositivo con JWT de su operador), y</li>
 *   <li>el controlador delega la conexión al servicio sin simularla.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class TerminalsControllerTest {

    private static final String ADMIN_ONLY = "hasAuthority('ROLE_admin')";
    private static final String ALL_ROLES =
            "hasAuthority('ROLE_admin') or hasAuthority('ROLE_waiter') or "
                    + "hasAuthority('ROLE_kitchen') or hasAuthority('ROLE_cashier')";
    private static final String AUTHENTICATED = "isAuthenticated()";

    @Mock
    private TerminalService terminalService;

    @InjectMocks
    private TerminalsController terminalsController;

    private TerminalResponse terminalResponse() {
        return new TerminalResponse(1, "TAB-01", "Tablet Salón 01", "Sala", true,
                "DISCONNECTED", "Desconectado", OffsetDateTime.parse("2026-11-27T10:00Z"));
    }

    @Test
    @DisplayName("RF-04: listar terminales delega en el servicio")
    void testListTerminals() {
        when(terminalService.listTerminals()).thenReturn(List.of(terminalResponse()));

        List<TerminalResponse> result = terminalsController.listTerminals();

        assertEquals(1, result.size());
        assertEquals("TAB-01", result.get(0).code());
        verify(terminalService).listTerminals();
    }

    @Test
    @DisplayName("RF-04: crear terminal delega en el servicio")
    void testCreateTerminal() {
        CreateTerminalRequest request = new CreateTerminalRequest("TAB-01", "Tablet Salón 01", "Sala");
        when(terminalService.createTerminal(request)).thenReturn(terminalResponse());

        TerminalResponse response = terminalsController.createTerminal(request);

        assertEquals("TAB-01", response.code());
        verify(terminalService).createTerminal(request);
    }

    @Test
    @DisplayName("RF-04: heartbeat delega al servicio con el código del dispositivo")
    void testHeartbeatDelegates() {
        TerminalResponse connected = new TerminalResponse(1, "TAB-01", "Tablet Salón 01", "Sala", true,
                "CONNECTED", "Conectado", OffsetDateTime.parse("2026-11-27T10:00Z"));
        when(terminalService.heartbeat("TAB-01")).thenReturn(connected);

        TerminalResponse response = terminalsController.heartbeat("TAB-01");

        assertEquals("CONNECTED", response.connectionStatus());
        verify(terminalService).heartbeat("TAB-01");
    }

    @Test
    @DisplayName("RF-04: heartbeat con terminal no autorizado propaga el 403 del servicio")
    void testHeartbeatUnauthorizedPropagatesForbidden() {
        when(terminalService.heartbeat("TAB-01"))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "El terminal no está autorizado"));

        ApiException error = assertThrows(ApiException.class, () -> terminalsController.heartbeat("TAB-01"));

        assertEquals(403, error.getStatus().value());
        assertEquals("El terminal no está autorizado", error.getMessage());
    }

    @Test
    @DisplayName("RF-04: heartbeat con código inexistente propaga el 404 del servicio")
    void testHeartbeatUnknownPropagatesNotFound() {
        when(terminalService.heartbeat("GHOST-99"))
                .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Terminal no encontrado"));

        ApiException error = assertThrows(ApiException.class, () -> terminalsController.heartbeat("GHOST-99"));

        assertEquals(404, error.getStatus().value());
        verify(terminalService).heartbeat("GHOST-99");
    }

    @Test
    @DisplayName("RF-04: autorizar/dar de baja delega con el request de autorización")
    void testAuthorizeTerminal() {
        AuthorizationRequest request = new AuthorizationRequest(true);
        when(terminalService.authorizeTerminal(1, request)).thenReturn(terminalResponse());

        TerminalResponse response = terminalsController.authorizeTerminal(1, request);

        assertEquals(Boolean.TRUE, response.authorized());
        verify(terminalService).authorizeTerminal(1, request);
    }

    @Test
    @DisplayName("RF-04: expresiones @PreAuthorize por endpoint")
    void testPreAuthorizeExpressions() throws Exception {
        Method list = TerminalsController.class.getMethod("listTerminals");
        assertEquals(ALL_ROLES, list.getAnnotation(PreAuthorize.class).value());

        Method create = TerminalsController.class.getMethod("createTerminal", CreateTerminalRequest.class);
        assertEquals(ADMIN_ONLY, create.getAnnotation(PreAuthorize.class).value());

        Method update = TerminalsController.class.getMethod("updateTerminal",
                Integer.class, UpdateTerminalRequest.class);
        assertEquals(ADMIN_ONLY, update.getAnnotation(PreAuthorize.class).value());

        Method authorize = TerminalsController.class.getMethod("authorizeTerminal",
                Integer.class, AuthorizationRequest.class);
        assertEquals(ADMIN_ONLY, authorize.getAnnotation(PreAuthorize.class).value());

        Method heartbeat = TerminalsController.class.getMethod("heartbeat", String.class);
        assertEquals(AUTHENTICATED, heartbeat.getAnnotation(PreAuthorize.class).value());
    }

    @Test
    @DisplayName("RF-04: todos los handlers del controlador tienen mapping HTTP (sin código muerto)")
    void testEveryPublicHandlerIsMapped() {
        for (Method method : TerminalsController.class.getDeclaredMethods()) {
            boolean hasMapping = method.isAnnotationPresent(
                    org.springframework.web.bind.annotation.GetMapping.class)
                    || method.isAnnotationPresent(
                    org.springframework.web.bind.annotation.PostMapping.class)
                    || method.isAnnotationPresent(
                    org.springframework.web.bind.annotation.PutMapping.class)
                    || method.isAnnotationPresent(
                    org.springframework.web.bind.annotation.PatchMapping.class)
                    || method.isAnnotationPresent(
                    org.springframework.web.bind.annotation.DeleteMapping.class);
            assertEquals(true, hasMapping,
                    "El método público " + method.getName() + " debe tener un mapping HTTP");
        }
    }
}