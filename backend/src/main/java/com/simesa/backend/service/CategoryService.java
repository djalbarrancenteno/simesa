package com.simesa.backend.service;

import com.simesa.backend.dto.CategoryRequest;
import com.simesa.backend.dto.CategoryResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Category;
import com.simesa.backend.model.Product;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gestión de categorías del menú (CH-M02-01, RF-06).
 */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository,
                           ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    /** Listar categorías. Por defecto solo activas; {@code includeInactive=true} incluye inactivas. */
    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(Boolean includeInactive) {
        List<Category> categories;
        if (Boolean.TRUE.equals(includeInactive)) {
            categories = categoryRepository.findAll();
        } else {
            categories = categoryRepository.findByIsActiveTrue();
        }
        return categories.stream().map(CategoryResponse::from).toList();
    }

    /** Obtener categoría por id (404 si no existe). */
    @Transactional(readOnly = true)
    public CategoryResponse getCategory(Integer id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada"));
        return CategoryResponse.from(category);
    }

    /** Crear categoría. El nombre debe ser único. */
    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        if (nombreCategoriaExiste(request.name(), null)) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre");
        }
        Category category = new Category();
        category.setName(request.name());
        category.setDescription(request.description());
        category.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        // (M4) Passthrough nullable del área de destino (RF-18, MODULO4_BACKEND_SPEC.md §4.4.6);
        // no se valida contra preparation_areas (decisión §11.3).
        category.setDestinationArea(request.destinationArea());
        try {
            Category saved = categoryRepository.saveAndFlush(category);
            return CategoryResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre");
        }
    }

    /** Actualizar categoría. El nombre debe ser único entre las demás categorías. */
    @Transactional
    public CategoryResponse updateCategory(Integer id, CategoryRequest request) {
        Category category = obtenerCategoria(id);
        if (nombreCategoriaExiste(request.name(), id)) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre");
        }
        category.setName(request.name());
        category.setDescription(request.description());
        category.setIsActive(request.isActive() == null ? category.getIsActive() : request.isActive());
        // (M4) Passthrough nullable del área de destino (RF-18, MODULO4_BACKEND_SPEC.md §4.4.6);
        // no se valida contra preparation_areas (decisión §11.3).
        category.setDestinationArea(request.destinationArea());
        try {
            Category saved = categoryRepository.save(category);
            return CategoryResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre");
        }
    }

    /** Desactivar categoría (soft delete). No permite si tiene productos asociados activos. */
    @Transactional
    public MessageResponse deactivateCategory(Integer id) {
        Category category = obtenerCategoria(id);
        boolean tieneProductosActivos = !productRepository.findByCategoryIdAndIsActiveTrue(id).isEmpty();
        if (tieneProductosActivos) {
            throw ApiException.conflict(
                    "No se puede desactivar la categoría: tiene productos asociados activos");
        }
        category.setIsActive(Boolean.FALSE);
        categoryRepository.save(category);
        return new MessageResponse("Categoría desactivada correctamente");
    }

    private boolean nombreCategoriaExiste(String name, Integer idExcluido) {
        return categoryRepository.findAll().stream()
                .anyMatch(c -> !c.getId().equals(idExcluido)
                        && c.getName().equalsIgnoreCase(name));
    }

    private Category obtenerCategoria(Integer id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada"));
    }
}
