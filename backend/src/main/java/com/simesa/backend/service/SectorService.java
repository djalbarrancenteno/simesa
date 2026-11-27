package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SectorRequest;
import com.simesa.backend.dto.SectorResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Sector;
import com.simesa.backend.repository.DiningTableRepository;
import com.simesa.backend.repository.SectorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gestión de sectores del salón (CH-M03-01, RF-11).
 * <p>
 * Trazabilidad: {@code MODULO3_BACKEND_SPEC.md §4.2}.
 */
@Service
public class SectorService {

    private final SectorRepository sectorRepository;
    private final DiningTableRepository diningTableRepository;

    public SectorService(SectorRepository sectorRepository,
                         DiningTableRepository diningTableRepository) {
        this.sectorRepository = sectorRepository;
        this.diningTableRepository = diningTableRepository;
    }

    /** Lista sectores ordenados por nombre ascendente con su conteo de mesas. */
    @Transactional(readOnly = true)
    public List<SectorResponse> listSectors() {
        return sectorRepository.findAllByOrderByNameAsc().stream()
                .map(sector -> SectorResponse.from(
                        sector,
                        diningTableRepository.findBySectorId(sector.getId()).size()))
                .toList();
    }

    /** Obtiene un sector por id (404 si no existe) con su conteo de mesas. */
    @Transactional(readOnly = true)
    public SectorResponse getSector(Integer id) {
        Sector sector = sectorRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Sector no encontrado"));
        return SectorResponse.from(sector, diningTableRepository.findBySectorId(sector.getId()).size());
    }

    /** Crea un sector (409 si ya existe un sector con ese nombre). */
    @Transactional
    public SectorResponse createSector(SectorRequest request) {
        if (sectorRepository.existsByName(request.name())) {
            throw ApiException.conflict("Ya existe un sector con ese nombre");
        }
        Sector sector = new Sector(request.name());
        Sector saved = sectorRepository.save(sector);
        return SectorResponse.from(saved, diningTableRepository.findBySectorId(saved.getId()).size());
    }

    /** Actualiza un sector (409 si el nombre queda duplicado). */
    @Transactional
    public SectorResponse updateSector(Integer id, SectorRequest request) {
        Sector sector = sectorRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Sector no encontrado"));
        if (sectorRepository.existsByName(request.name()) && !request.name().equals(sector.getName())) {
            throw ApiException.conflict("Ya existe un sector con ese nombre");
        }
        sector.setName(request.name());
        Sector saved = sectorRepository.save(sector);
        return SectorResponse.from(saved, diningTableRepository.findBySectorId(saved.getId()).size());
    }

    /** Elimina un sector (409 si tiene mesas asociadas). */
    @Transactional
    public MessageResponse deleteSector(Integer id) {
        Sector sector = sectorRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Sector no encontrado"));
        if (!diningTableRepository.findBySectorId(id).isEmpty()) {
            throw ApiException.conflict("No se puede eliminar el sector: tiene mesas asociadas");
        }
        sectorRepository.delete(sector);
        return new MessageResponse("Sector eliminado correctamente");
    }
}
