package com.simesa.backend.controller;

import com.simesa.backend.dto.PreparationAreaRequest;
import com.simesa.backend.dto.PreparationAreaResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.PreparationAreaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para PreparationAreaController (RF-18, CH-M04-01,
 * MODULO4_BACKEND_SPEC.md §9.2): Mockito puro, sin MockMvc. La verificación de
 * los @PreAuthorize es responsabilidad de @security (doctrina M3 §9.2).
 */
@ExtendWith(MockitoExtension.class)
class PreparationAreaControllerTest {

    @Mock
    private PreparationAreaService preparationAreaService;

    @InjectMocks
    private PreparationAreaController preparationAreaController;

    private PreparationAreaRequest request;
    private PreparationAreaResponse response;

    @BeforeEach
    void setUp() {
        request = new PreparationAreaRequest("Cocina", "Cocina general", true);
        response = new PreparationAreaResponse(1, "Cocina", "Cocina general", true, 2, null, null);
    }

    @Test
    @DisplayName("M4 §4.2.1: GET lista delega en el servicio")
    void testListAreas() {
        when(preparationAreaService.listAreas()).thenReturn(List.of(response));

        List<PreparationAreaResponse> areas = preparationAreaController.listAreas();

        assertEquals(1, areas.size());
        assertEquals("Cocina", areas.get(0).name());
        verify(preparationAreaService).listAreas();
    }

    @Test
    @DisplayName("M4 §4.2.2: POST responde 201 y delega el request")
    void testCreateAreaCreated() {
        when(preparationAreaService.createArea(request)).thenReturn(response);

        ResponseEntity<PreparationAreaResponse> entity = preparationAreaController.createArea(request);

        assertEquals(HttpStatus.CREATED, entity.getStatusCode());
        assertEquals(201, entity.getStatusCode().value());
        assertNotNull(entity.getBody());
        assertEquals("Cocina", entity.getBody().name());
        verify(preparationAreaService).createArea(request);
    }

    @Test
    @DisplayName("M4 §4.2.3: PUT responde 200 y delega id + request")
    void testUpdateAreaOk() {
        PreparationAreaResponse updated = new PreparationAreaResponse(1, "Cocina", "Nueva desc", false, 2, null, null);
        when(preparationAreaService.updateArea(1, request)).thenReturn(updated);

        PreparationAreaResponse result = preparationAreaController.updateArea(1, request);

        assertEquals("Nueva desc", result.description());
        assertEquals(Boolean.FALSE, result.isActive());
        verify(preparationAreaService).updateArea(1, request);
    }

    @Test
    @DisplayName("M4 §4.2.4: DELETE responde 204 sin cuerpo y delega el id")
    void testDeleteAreaNoContent() {
        ResponseEntity<Void> entity = preparationAreaController.deleteArea(5);

        assertEquals(HttpStatus.NO_CONTENT, entity.getStatusCode());
        assertEquals(204, entity.getStatusCode().value());
        assertNull(entity.getBody(), "204 sin cuerpo (§11.13)");
        verify(preparationAreaService).deleteArea(5);
    }

    @Test
    @DisplayName("M4 §9.2: el 404 del servicio se propaga con su estado")
    void testUpdateAreaPropagatesNotFound() {
        when(preparationAreaService.updateArea(eq(99), any(PreparationAreaRequest.class)))
                .thenThrow(ApiException.notFound("Área de preparación no encontrada"));

        ApiException ex = assertThrows(ApiException.class,
                () -> preparationAreaController.updateArea(99, request));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Área de preparación no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("M4 §9.2: el 409 del servicio se propaga con su estado")
    void testCreateAreaPropagatesConflict() {
        when(preparationAreaService.createArea(request))
                .thenThrow(ApiException.conflict("Ya existe un área de preparación con ese nombre"));

        ApiException ex = assertThrows(ApiException.class,
                () -> preparationAreaController.createArea(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Ya existe un área de preparación con ese nombre", ex.getMessage());
    }
}
