package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.TableRequest;
import com.simesa.backend.dto.TableResponse;
import com.simesa.backend.dto.TableStatusRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.service.TableService;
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

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para TableController (CH-M03-01, CH-M03-02), sin MockMvc.
 */
@ExtendWith(MockitoExtension.class)
class TableControllerTest {

    @Mock
    private TableService tableService;

    @InjectMocks
    private TableController tableController;

    private TableResponse tableResponse;

    @BeforeEach
    void setUp() {
        tableResponse = new TableResponse(10, 1, "Salon Principal", "M-01", 4,
                TableStatus.AVAILABLE, "Disponible", true, null, null, null);
    }

    @Test
    @DisplayName("CH-M03-01: Listar mesas con filtros")
    void testListTables() {
        when(tableService.listTables(1, TableStatus.AVAILABLE, Boolean.TRUE))
                .thenReturn(List.of(tableResponse));

        List<TableResponse> result = tableController.listTables(1, TableStatus.AVAILABLE, Boolean.TRUE);

        assertEquals(1, result.size());
        assertEquals("M-01", result.get(0).numberIdentifier());
        verify(tableService).listTables(1, TableStatus.AVAILABLE, Boolean.TRUE);
    }

    @Test
    @DisplayName("CH-M03-01: Obtener mesa por id")
    void testGetTable() {
        when(tableService.getTable(10)).thenReturn(tableResponse);

        TableResponse result = tableController.getTable(10);

        assertEquals("M-01", result.numberIdentifier());
        verify(tableService).getTable(10);
    }

    @Test
    @DisplayName("CH-M03-01: Crear mesa responde 201")
    void testCreateTable() {
        when(tableService.createTable(new TableRequest(1, "M-05", 4, null, null))).thenReturn(tableResponse);

        ResponseEntity<TableResponse> entity =
                tableController.createTable(new TableRequest(1, "M-05", 4, null, null));

        assertEquals(201, entity.getStatusCode().value());
        assertEquals("M-01", entity.getBody().numberIdentifier());
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar mesa")
    void testUpdateTable() {
        when(tableService.updateTable(10, new TableRequest(1, "M-01", 6, null, null))).thenReturn(tableResponse);

        TableResponse result = tableController.updateTable(10, new TableRequest(1, "M-01", 6, null, null));

        assertEquals("M-01", result.numberIdentifier());
        verify(tableService).updateTable(10, new TableRequest(1, "M-01", 6, null, null));
    }

    @Test
    @DisplayName("CH-M03-02: Desactivar mesa responde mensaje")
    void testDeleteTable() {
        when(tableService.deleteTable(10)).thenReturn(new MessageResponse("Mesa desactivada correctamente"));

        ResponseEntity<MessageResponse> entity = tableController.deleteTable(10);

        assertEquals(200, entity.getStatusCode().value());
        assertTrue(entity.getBody().message().contains("desactivada"));
    }

    @Test
    @DisplayName("CH-M03-02: Cambiar estado de mesa (rol resuelto por SecurityUtils)")
    void testPatchStatus() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("mesonero1", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_waiter"))));
        when(tableService.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED), "waiter")).thenReturn(tableResponse);

        ResponseEntity<TableResponse> entity =
                tableController.patchStatus(10, new TableStatusRequest(TableStatus.RESERVED));

        assertEquals(200, entity.getStatusCode().value());
        assertEquals("M-01", entity.getBody().numberIdentifier());
    }

    @Test
    @DisplayName("CH-M03-01: Mesa inexistente propaga excepcion")
    void testGetTableNotFound() {
        when(tableService.getTable(99)).thenThrow(ApiException.notFound("Mesa no encontrada"));

        assertThrows(ApiException.class, () -> tableController.getTable(99));
    }

    @org.junit.jupiter.api.AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }
}
