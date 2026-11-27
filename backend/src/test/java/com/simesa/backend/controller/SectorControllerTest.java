package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SectorRequest;
import com.simesa.backend.dto.SectorResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.SectorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para SectorController (CH-M03-01), sin MockMvc.
 */
@ExtendWith(MockitoExtension.class)
class SectorControllerTest {

    @Mock
    private SectorService sectorService;

    @InjectMocks
    private SectorController sectorController;

    private SectorResponse sectorResponse;

    @BeforeEach
    void setUp() {
        sectorResponse = new SectorResponse(1, "Salon Principal", 2, null, null);
    }

    @Test
    @DisplayName("CH-M03-01: Listar sectores")
    void testListSectors() {
        when(sectorService.listSectors()).thenReturn(List.of(sectorResponse));

        List<SectorResponse> result = sectorController.listSectors();

        assertEquals(1, result.size());
        assertEquals("Salon Principal", result.get(0).name());
        verify(sectorService).listSectors();
    }

    @Test
    @DisplayName("CH-M03-01: Obtener sector por id")
    void testGetSector() {
        when(sectorService.getSector(1)).thenReturn(sectorResponse);

        SectorResponse result = sectorController.getSector(1);

        assertEquals("Salon Principal", result.name());
        verify(sectorService).getSector(1);
    }

    @Test
    @DisplayName("CH-M03-01: Crear sector responde 201")
    void testCreateSector() {
        when(sectorService.createSector(new SectorRequest("Terraza")))
                .thenReturn(new SectorResponse(2, "Terraza", 0, null, null));

        ResponseEntity<SectorResponse> entity = sectorController.createSector(new SectorRequest("Terraza"));

        assertEquals(201, entity.getStatusCode().value());
        assertEquals("Terraza", entity.getBody().name());
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar sector")
    void testUpdateSector() {
        when(sectorService.updateSector(1, new SectorRequest("Salon Principal"))).thenReturn(sectorResponse);

        SectorResponse result = sectorController.updateSector(1, new SectorRequest("Salon Principal"));

        assertEquals("Salon Principal", result.name());
        verify(sectorService).updateSector(1, new SectorRequest("Salon Principal"));
    }

    @Test
    @DisplayName("CH-M03-01: Eliminar sector responde mensaje")
    void testDeleteSector() {
        when(sectorService.deleteSector(1)).thenReturn(new MessageResponse("Sector eliminado correctamente"));

        ResponseEntity<MessageResponse> entity = sectorController.deleteSector(1);

        assertEquals(200, entity.getStatusCode().value());
        assertTrue(entity.getBody().message().contains("eliminado"));
    }

    @Test
    @DisplayName("CH-M03-01: Sector inexistente propaga excepcion")
    void testGetSectorNotFound() {
        when(sectorService.getSector(99)).thenThrow(ApiException.notFound("Sector no encontrado"));

        assertThrows(ApiException.class, () -> sectorController.getSector(99));
    }
}
