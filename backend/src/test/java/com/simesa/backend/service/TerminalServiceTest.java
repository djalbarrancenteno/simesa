package com.simesa.backend.service;

import com.simesa.backend.dto.AuthorizationRequest;
import com.simesa.backend.dto.CreateTerminalRequest;
import com.simesa.backend.dto.TerminalResponse;
import com.simesa.backend.dto.UpdateTerminalRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Terminal;
import com.simesa.backend.model.enums.TerminalStatus;
import com.simesa.backend.repository.TerminalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para TerminalService (CH-M01-06, RF-04).
 * <p>
 * (RF-04, 27-11-2026) Estado de conexión real: todo terminal inicia
 * {@code DISCONNECTED}; la ÚNICA vía a {@code CONNECTED} es el latido de un
 * dispositivo sobre un terminal autorizado. Ninguna otra operación (crear,
 * editar, autorizar) conecta artificialmente un terminal.
 */
@ExtendWith(MockitoExtension.class)
class TerminalServiceTest {

    @Mock
    private TerminalRepository terminalRepository;

    @InjectMocks
    private TerminalService terminalService;

    private Terminal terminal;

    @BeforeEach
    void setUp() {
        terminal = new Terminal("TAB-01", "Tablet Salón 01", "Sala");
        terminal.setId(1);
        terminal.setIsAuthorized(true);
        terminal.setConnectionStatus(TerminalStatus.DISCONNECTED);
    }

    private Terminal savedCopy(Terminal source) {
        // El repositorio mockeado devuelve la misma instancia persistida.
        return source;
    }

    @Test
    @DisplayName("RF-04: crear terminal lo deja sin autorizar y DISCONNECTED")
    void testCreateTerminalStartsDisconnected() {
        when(terminalRepository.findByCode("TAB-01")).thenReturn(Optional.empty());
        when(terminalRepository.saveAndFlush(any(Terminal.class)))
                .thenAnswer(invocation -> savedCopy(invocation.getArgument(0)));

        TerminalResponse response = terminalService.createTerminal(
                new CreateTerminalRequest("TAB-01", "Tablet Salón 01", "Sala"));

        assertEquals("DISCONNECTED", response.connectionStatus());
        assertEquals("Desconectado", response.connectionStatusLabel());
        assertEquals(Boolean.FALSE, response.authorized());
    }

    @Test
    @DisplayName("RF-04: crear terminal con código duplicado responde 409")
    void testCreateTerminalDuplicatedCode() {
        when(terminalRepository.findByCode("TAB-01")).thenReturn(Optional.of(terminal));

        ApiException error = assertThrows(ApiException.class, () -> terminalService.createTerminal(
                new CreateTerminalRequest("TAB-01", "Tablet Salón 01", "Sala")));

        assertEquals(409, error.getStatus().value());
        assertEquals("El código del terminal ya existe", error.getMessage());
        verify(terminalRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("RF-04: heartbeat sobre terminal autorizado lo conecta")
    void testHeartbeatConnectsAuthorizedTerminal() {
        when(terminalRepository.findByCode("TAB-01")).thenReturn(Optional.of(terminal));
        when(terminalRepository.save(any(Terminal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TerminalResponse response = terminalService.heartbeat("TAB-01");

        assertEquals("CONNECTED", response.connectionStatus());
        assertEquals("Conectado", response.connectionStatusLabel());
        verify(terminalRepository).save(terminal);
    }

    @Test
    @DisplayName("RF-04: heartbeat sobre terminal NO autorizado responde 403 y no conecta")
    void testHeartbeatUnauthorizedTerminalIsRejected() {
        terminal.setIsAuthorized(false);
        when(terminalRepository.findByCode("TAB-01")).thenReturn(Optional.of(terminal));

        ApiException error = assertThrows(ApiException.class,
                () -> terminalService.heartbeat("TAB-01"));

        assertEquals(403, error.getStatus().value());
        assertEquals("El terminal no está autorizado", error.getMessage());
        assertEquals(TerminalStatus.DISCONNECTED, terminal.getConnectionStatus());
        verify(terminalRepository, never()).save(any());
    }

    @Test
    @DisplayName("RF-04: heartbeat con código inexistente responde 404")
    void testHeartbeatUnknownCodeIsRejected() {
        when(terminalRepository.findByCode("GHOST-99")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> terminalService.heartbeat("GHOST-99"));

        assertEquals(404, error.getStatus().value());
        assertEquals("Terminal no encontrado", error.getMessage());
    }

    @Test
    @DisplayName("RF-04: autorizar un terminal NO lo conecta (solo habilita)")
    void testAuthorizeTerminalDoesNotConnect() {
        when(terminalRepository.findById(1)).thenReturn(Optional.of(terminal));
        when(terminalRepository.save(any(Terminal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TerminalResponse response = terminalService.authorizeTerminal(1, new AuthorizationRequest(true));

        assertEquals(Boolean.TRUE, response.authorized());
        assertEquals("DISCONNECTED", response.connectionStatus());
    }

    @Test
    @DisplayName("RF-04: dar de baja (desautorizar) un terminal conectado no cambia su conexión")
    void testDeauthorizeConnectedTerminalKeepsConnection() {
        terminal.setConnectionStatus(TerminalStatus.CONNECTED);
        when(terminalRepository.findById(1)).thenReturn(Optional.of(terminal));
        when(terminalRepository.save(any(Terminal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TerminalResponse response = terminalService.authorizeTerminal(1, new AuthorizationRequest(false));

        assertEquals(Boolean.FALSE, response.authorized());
        assertEquals("CONNECTED", response.connectionStatus());
    }

    @Test
    @DisplayName("RF-04: actualizar nombre/área NO conecta el terminal")
    void testUpdateTerminalDoesNotConnect() {
        when(terminalRepository.findById(1)).thenReturn(Optional.of(terminal));
        when(terminalRepository.save(any(Terminal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TerminalResponse response = terminalService.updateTerminal(1,
                new UpdateTerminalRequest("Tablet VIP", "Caja"));

        assertEquals("Tablet VIP", response.name());
        assertEquals("Caja", response.areaType());
        assertEquals("DISCONNECTED", response.connectionStatus());
    }

    @Test
    @DisplayName("RF-04: terminal migrado con conexión NULL se lee como DISCONNECTED")
    void testLegacyNullConnectionReadsAsDisconnected() {
        Terminal legacy = new Terminal("OLD-01", "Terminal antiguo", "Cocina");
        legacy.setId(2);
        legacy.setIsAuthorized(true);
        // Simula una fila migrada antes de existir la columna.
        legacy.setConnectionStatus(null);

        when(terminalRepository.findByCode("OLD-01")).thenReturn(Optional.of(legacy));
        when(terminalRepository.save(any(Terminal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(TerminalStatus.DISCONNECTED, legacy.getConnectionStatus());

        TerminalResponse response = terminalService.heartbeat("OLD-01");

        assertEquals("CONNECTED", response.connectionStatus());
    }

    @Test
    @DisplayName("RF-04: área inválida responde 400")
    void testCreateTerminalInvalidArea() {
        ApiException error = assertThrows(ApiException.class, () -> terminalService.createTerminal(
                new CreateTerminalRequest("TAB-02", "Terminal", "Patio")));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("Área inválida"));
    }
}