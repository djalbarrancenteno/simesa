package com.simesa.backend.controller;

import com.simesa.backend.dto.CategoryRequest;
import com.simesa.backend.dto.CategoryResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.service.CategoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para CategoryController (CH-M02-01).
 */
@ExtendWith(MockitoExtension.class)
class CategoryControllerTest {

    @Mock
    private CategoryService categoryService;

    @InjectMocks
    private CategoryController categoryController;

    private CategoryRequest categoryRequest;
    private CategoryResponse categoryResponse;

    @BeforeEach
    void setUp() {
        // CategoryRequest record requiere: name, description, isActive
        categoryRequest = new CategoryRequest("Bebidas", "Bebidas refrescantes", true);

        // CategoryResponse record requiere: id, name, description, isActive
        categoryResponse = new CategoryResponse(1, "Bebidas", "Bebidas refrescantes", true);
    }

    @Test
    @DisplayName("CH-M02-01: Listar categorías")
    void testListCategories() {
        when(categoryService.listCategories(null))
                .thenReturn(java.util.Collections.singletonList(categoryResponse));

        List<CategoryResponse> result = categoryController.listCategories(null);

        assertFalse(result.isEmpty());
        assertEquals("Bebidas", result.get(0).name());
        verify(categoryService).listCategories(null);
    }

    @Test
    @DisplayName("CH-M02-01: Listar todas las categorías")
    void testListCategoriesIncludeInactive() {
        when(categoryService.listCategories(Boolean.TRUE))
                .thenReturn(java.util.Collections.singletonList(categoryResponse));

        List<CategoryResponse> result = categoryController.listCategories(Boolean.TRUE);

        assertFalse(result.isEmpty());
        verify(categoryService).listCategories(Boolean.TRUE);
    }

    @Test
    @DisplayName("CH-M02-01: Crear categoría")
    void testCreateCategory() {
        when(categoryService.createCategory(categoryRequest))
                .thenReturn(categoryResponse);

        CategoryResponse result = categoryController.createCategory(categoryRequest);

        assertNotNull(result);
        assertEquals("Bebidas", result.name());
        verify(categoryService).createCategory(categoryRequest);
    }

    @Test
    @DisplayName("CH-M02-01: Actualizar categoría")
    void testUpdateCategory() {
        when(categoryService.updateCategory(1, categoryRequest))
                .thenReturn(categoryResponse);

        CategoryResponse result = categoryController.updateCategory(1, categoryRequest);

        assertNotNull(result);
        assertEquals("Bebidas", result.name());
        verify(categoryService).updateCategory(1, categoryRequest);
    }

    @Test
    @DisplayName("CH-M02-01: Desactivar categoría")
    void testDeactivateCategory() {
        when(categoryService.deactivateCategory(1))
                .thenReturn(new MessageResponse("Categoria desactivada correctamente"));

        MessageResponse result = categoryController.deactivateCategory(1);

        assertNotNull(result);
        assertTrue(result.message().contains("desactivada"));
        verify(categoryService).deactivateCategory(1);
    }

    @Test
    @DisplayName("CH-M02-01: Desactivar categoría con productos activos - debería fallar")
    void testDeactivateCategoryWithProducts() {
        when(categoryService.deactivateCategory(1))
                .thenThrow(ApiException.conflict(
                        "No se puede desactivar la categoria: tiene productos asociados activos"));

        assertThrows(ApiException.class, () -> categoryController.deactivateCategory(1));
    }
}
