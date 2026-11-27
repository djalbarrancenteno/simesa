package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SectorRequest;
import com.simesa.backend.dto.SectorResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Sector;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.SectorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para SectorService (CH-M03-01).
 */
@ExtendWith(MockitoExtension.class)
class SectorServiceTest {

    @Mock
    private SectorRepository sectorRepository;

    @Mock
    private DiningTableRepository diningTableRepository;

    @InjectMocks
    private SectorService sectorService;

    private Sector sector;

    @BeforeEach
    void setUp() {
        sector = new Sector("Salon Principal");
        sector.setId(1);
    }

    @Test
    @DisplayName("CH-M03-01: Listar sectores con conteo de mesas")
    void testListSectors() {
        when(sectorRepository.findAllByOrderByNameAsc()).thenReturn(List.of(sector));
        when(diningTableRepository.findBySectorId(1)).thenReturn(Collections.emptyList());

        List<SectorResponse> responses = sectorService.listSectors();

        assertEquals(1, responses.size());
        assertEquals("Salon Principal", responses.get(0).name());
        assertEquals(0, responses.get(0).tablesCount());
    }

    @Test
    @DisplayName("CH-M03-01: Obtener sector por id")
    void testGetSector() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.findBySectorId(1)).thenReturn(Collections.emptyList());

        SectorResponse response = sectorService.getSector(1);

        assertEquals("Salon Principal", response.name());
    }

    @Test
    @DisplayName("CH-M03-01: Obtener sector inexistente responde 404")
    void testGetSectorNotFound() {
        when(sectorRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> sectorService.getSector(99));
        assertTrue(ex.getMessage().contains("no encontrado"));
    }

    @Test
    @DisplayName("CH-M03-01: Crear sector")
    void testCreateSector() {
        when(sectorRepository.existsByName("Terraza")).thenReturn(false);
        when(sectorRepository.save(any(Sector.class))).thenAnswer(inv -> {
            Sector s = inv.getArgument(0);
            s.setId(2);
            return s;
        });
        when(diningTableRepository.findBySectorId(2)).thenReturn(Collections.emptyList());

        SectorResponse response = sectorService.createSector(new SectorRequest("Terraza"));

        assertEquals("Terraza", response.name());
        verify(sectorRepository).save(any(Sector.class));
    }

    @Test
    @DisplayName("CH-M03-01: Crear sector con nombre duplicado responde 409")
    void testCreateSectorDuplicateName() {
        when(sectorRepository.existsByName("Terraza")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> sectorService.createSector(new SectorRequest("Terraza")));
        assertTrue(ex.getMessage().contains("Ya existe"));
        verify(sectorRepository, never()).save(any(Sector.class));
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar sector conservando su nombre")
    void testUpdateSectorSameName() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(sectorRepository.existsByName("Salon Principal")).thenReturn(true);
        when(sectorRepository.save(any(Sector.class))).thenAnswer(inv -> inv.getArgument(0));
        when(diningTableRepository.findBySectorId(1)).thenReturn(Collections.emptyList());

        SectorResponse response = sectorService.updateSector(1, new SectorRequest("Salon Principal"));

        assertEquals("Salon Principal", response.name());
        verify(sectorRepository).save(any(Sector.class));
    }

    @Test
    @DisplayName("CH-M03-01: Actualizar sector con nombre duplicado en otro sector responde 409")
    void testUpdateSectorDuplicateName() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(sectorRepository.existsByName("Terraza")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> sectorService.updateSector(1, new SectorRequest("Terraza")));
        assertTrue(ex.getMessage().contains("Ya existe"));
        verify(sectorRepository, never()).save(any(Sector.class));
    }

    @Test
    @DisplayName("CH-M03-01: No eliminar sector con mesas asociadas")
    void testDeleteSectorWithTables() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.findBySectorId(1)).thenReturn(List.of(new DiningTable()));

        ApiException ex = assertThrows(ApiException.class, () -> sectorService.deleteSector(1));
        assertTrue(ex.getMessage().contains("mesas asociadas"));
        verify(sectorRepository, never()).delete(any(Sector.class));
    }

    @Test
    @DisplayName("CH-M03-01: Eliminar sector sin mesas")
    void testDeleteSector() {
        when(sectorRepository.findById(1)).thenReturn(Optional.of(sector));
        when(diningTableRepository.findBySectorId(1)).thenReturn(Collections.emptyList());

        MessageResponse message = sectorService.deleteSector(1);

        assertTrue(message.message().contains("eliminado"));
        verify(sectorRepository).delete(sector);
    }
}
