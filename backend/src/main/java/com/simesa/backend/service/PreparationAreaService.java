package com.simesa.backend.service;

import com.simesa.backend.dto.PreparationAreaRequest;
import com.simesa.backend.dto.PreparationAreaResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import com.simesa.backend.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Gestión del catálogo de áreas de preparación (RF-18, CH-M04-01).
 * <p>
 * Trazabilidad: {@code MODULO4_BACKEND_SPEC.md §4.2}. Las referencias de categorías y
 * productos son por nombre (String, decisión §11.2): el renombrado y la eliminación se
 * bloquean con 409 mientras exista alguna referencia al nombre actual (§4.2.3 / §4.2.4).
 * La unicidad de {@code name} cubre todas las filas, incluidas las inactivas (§4.2.2).
 */
@Service
public class PreparationAreaService {

    private final PreparationAreaRepository preparationAreaRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public PreparationAreaService(PreparationAreaRepository preparationAreaRepository,
                                  CategoryRepository categoryRepository,
                                  ProductRepository productRepository) {
        this.preparationAreaRepository = preparationAreaRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    /**
     * Lista todas las áreas (activas e inactivas) ordenadas por nombre ascendente con su
     * conteo de categorías asociadas (incluye inactivas; GET /api/preparation-areas, §4.2.1).
     */
    @Transactional(readOnly = true)
    public List<PreparationAreaResponse> listAreas() {
        return preparationAreaRepository.findAllByOrderByNameAsc().stream()
                .map(area -> PreparationAreaResponse.from(
                        area,
                        categoryRepository.countByDestinationArea(area.getName())))
                .toList();
    }

    /**
     * Crea un área (POST /api/preparation-areas, §4.2.2): 409 si el nombre ya existe
     * (incluye inactivas); {@code isActive} default {@code true}; {@code description} nullable.
     */
    @Transactional
    public PreparationAreaResponse createArea(PreparationAreaRequest request) {
        if (preparationAreaRepository.existsByName(request.name())) {
            throw ApiException.conflict("Ya existe un área de preparación con ese nombre");
        }
        PreparationArea area = new PreparationArea();
        area.setName(request.name());
        area.setDescription(request.description());
        area.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        try {
            PreparationArea saved = preparationAreaRepository.saveAndFlush(area);
            return toResponse(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe un área de preparación con ese nombre");
        }
    }

    /**
     * Actualiza un área (PUT /api/preparation-areas/{id}, §4.2.3): 404 inexistente;
     * 409 renombrado con referencias (categorías o productos por nombre);
     * 409 nombre duplicado; {@code description} e {@code isActive} siempre editables,
     * incluso con referencias (§4.2.3 regla 3).
     */
    @Transactional
    public PreparationAreaResponse updateArea(Integer id, PreparationAreaRequest request) {
        PreparationArea area = preparationAreaRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Área de preparación no encontrada"));
        boolean nameChanged = !Objects.equals(request.name(), area.getName());
        if (nameChanged && isReferenced(area.getName())) {
            throw ApiException.conflict("No se puede renombrar el área: tiene categorías o productos asociados");
        }
        if (nameChanged && preparationAreaRepository.existsByName(request.name())) {
            throw ApiException.conflict("Ya existe un área de preparación con ese nombre");
        }
        area.setName(request.name());
        area.setDescription(request.description());
        area.setIsActive(request.isActive() == null ? area.getIsActive() : request.isActive());
        PreparationArea saved = preparationAreaRepository.save(area);
        return toResponse(saved);
    }

    /**
     * Elimina físicamente un área (DELETE /api/preparation-areas/{id}, §4.2.4 / §11.13):
     * 404 inexistente; 409 con referencias. Tras el borrado el nombre puede recrearse
     * (los snapshots históricos de ítems son cadenas independientes).
     */
    @Transactional
    public void deleteArea(Integer id) {
        PreparationArea area = preparationAreaRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Área de preparación no encontrada"));
        if (isReferenced(area.getName())) {
            throw ApiException.conflict("No se puede eliminar el área: tiene categorías o productos asociados");
        }
        preparationAreaRepository.delete(area);
    }

    /** Verifica si el nombre del área está referenciado por categorías o productos (por nombre, §11.2). */
    private boolean isReferenced(String name) {
        return categoryRepository.existsByDestinationArea(name)
                || productRepository.existsByDestinationArea(name);
    }

    private PreparationAreaResponse toResponse(PreparationArea area) {
        return PreparationAreaResponse.from(area, categoryRepository.countByDestinationArea(area.getName()));
    }
}
