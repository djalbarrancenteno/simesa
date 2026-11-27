package com.simesa.backend.service;

import com.simesa.backend.dto.CategoryRequest;
import com.simesa.backend.dto.CategoryResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Category;
import com.simesa.backend.model.Product;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para CategoryService (CH-M02-01).
 */
@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private CategoryService categoryService;

    private Category category;
    private CategoryRequest categoryRequest;

    @BeforeEach
    void setUp() {
        category = new Category();
        category.setId(1);
        category.setName("Bebidas");
        category.setDescription("Bebidas refrescantes");
        category.setIsActive(true);

        // CategoryRequest record requiere: name, description, isActive
        categoryRequest = new CategoryRequest("Bebidas", "Bebidas refrescantes", true);
    }

    @Test
    @DisplayName("CH-M02-01: Crear categoría")
    void testCreateCategory() {
        when(categoryRepository.findAll()).thenReturn(Collections.emptyList());
        when(categoryRepository.saveAndFlush(any(Category.class))).thenReturn(category);

        CategoryResponse response = categoryService.createCategory(categoryRequest);

        assertNotNull(response);
        assertEquals("Bebidas", response.name());
        verify(categoryRepository).saveAndFlush(any(Category.class));
    }

    @Test
    @DisplayName("CH-M02-01: Crear categoría - nombre duplicado")
    void testCreateCategoryDuplicateName() {
        Category otra = new Category();
        otra.setId(2);
        otra.setName("BEBIDAS");

        when(categoryRepository.findAll()).thenReturn(Collections.singletonList(otra));

        ApiException ex = assertThrows(ApiException.class,
                () -> categoryService.createCategory(categoryRequest));

        assertTrue(ex.getMessage().contains("Ya existe"));
        verify(categoryRepository, never()).saveAndFlush(any(Category.class));
    }

    @Test
    @DisplayName("CH-M02-01: Actualizar categoría")
    void testUpdateCategory() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(categoryRepository.findAll()).thenReturn(Collections.emptyList());
        when(categoryRepository.save(any(Category.class))).thenReturn(category);

        CategoryResponse response = categoryService.updateCategory(1, categoryRequest);

        assertNotNull(response);
        assertEquals("Bebidas", response.name());
        verify(categoryRepository).save(any(Category.class));
    }

    @Test
    @DisplayName("CH-M02-01: Desactivar categoría sin productos activos")
    void testDeactivateCategoryWithoutProducts() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.findByCategoryIdAndIsActiveTrue(1)).thenReturn(Collections.emptyList());

        categoryService.deactivateCategory(1);

        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(captor.capture());
        assertEquals(Boolean.FALSE, captor.getValue().getIsActive());
    }

    @Test
    @DisplayName("CH-M02-01: No permitir desactivar categoría con productos activos")
    void testDeactivateCategoryWithProducts() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.findByCategoryIdAndIsActiveTrue(1))
                .thenReturn(Collections.singletonList(new Product()));

        assertThrows(ApiException.class, () -> categoryService.deactivateCategory(1));
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    @DisplayName("CH-M02-01: Listar categorías activas")
    void testListCategoriesActive() {
        when(categoryRepository.findByIsActiveTrue()).thenReturn(Collections.singletonList(category));

        List<CategoryResponse> responses = categoryService.listCategories(Boolean.FALSE);

        assertFalse(responses.isEmpty());
        assertEquals("Bebidas", responses.get(0).name());
    }

    @Test
    @DisplayName("CH-M02-01: Listar todas las categorías")
    void testListCategoriesAll() {
        when(categoryRepository.findAll()).thenReturn(Collections.singletonList(category));

        List<CategoryResponse> responses = categoryService.listCategories(Boolean.TRUE);

        assertFalse(responses.isEmpty());
        assertEquals("Bebidas", responses.get(0).name());
    }

    @Test
    @DisplayName("M4 §4.4.6: destinationArea se persiste como passthrough nullable")
    void testCreateCategoryDestinationAreaPassthrough() {
        when(categoryRepository.findAll()).thenReturn(Collections.emptyList());
        when(categoryRepository.saveAndFlush(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse response = categoryService.createCategory(
                new CategoryRequest("Postres", "Postres del día", true, "Barra"));

        // passthrough: se persiste y expone tal cual, sin validación contra preparation_areas (§11.3)
        assertEquals("Barra", response.destinationArea());
        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).saveAndFlush(captor.capture());
        assertEquals("Barra", captor.getValue().getDestinationArea());
    }
}
