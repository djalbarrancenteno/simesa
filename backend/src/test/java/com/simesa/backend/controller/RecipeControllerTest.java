package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.RecipeRequest;
import com.simesa.backend.dto.RecipeResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.service.RecipeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de integración para RecipeController (CH-M02-03).
 */
@ExtendWith(MockitoExtension.class)
class RecipeControllerTest {

    @Mock
    private RecipeService recipeService;

    @InjectMocks
    private RecipeController recipeController;

    private RecipeRequest recipeRequest;
    private RecipeResponse recipeResponse;
    private Recipe recipe;
    private Product product;
    private Supply supply;

    @BeforeEach
    void setUp() {
        supply = new Supply();
        supply.setId(1);
        supply.setName("Pechuga de Pollo");
        supply.setStockCurrent(BigDecimal.valueOf(500));

        product = new Product();
        product.setId(1);
        product.setName("Plato Compuesto");
        product.setIsComposite(true);

        recipe = new Recipe();
        recipe.setId(1);
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(BigDecimal.valueOf(200));

        // RecipeResponse record: se construye desde la entidad con el mapper de dominio
        recipeResponse = RecipeResponse.from(recipe);

        // RecipeRequest record requiere: productId, supplyId, quantity
        recipeRequest = new RecipeRequest(1, 1, BigDecimal.valueOf(200));
    }

    @Test
    @DisplayName("CH-M02-03: Crear línea de receta")
    void testCreateRecipe() {
        when(recipeService.createRecipe(recipeRequest)).thenReturn(recipeResponse);

        RecipeResponse result = recipeController.createRecipe(recipeRequest);

        assertNotNull(result);
        assertEquals("Pechuga de Pollo", result.supplyName());
        assertEquals(BigDecimal.valueOf(200), result.quantity());
        verify(recipeService).createRecipe(recipeRequest);
    }

    @Test
    @DisplayName("CH-M02-03: Crear línea de receta - producto no encontrado")
    void testCreateRecipeProductNotFound() {
        when(recipeService.createRecipe(recipeRequest))
                .thenThrow(ApiException.notFound("Producto no encontrado"));

        assertThrows(ApiException.class, () -> recipeController.createRecipe(recipeRequest));
    }

    @Test
    @DisplayName("CH-M02-03: Crear línea de receta - insumo no encontrado")
    void testCreateRecipeSupplyNotFound() {
        when(recipeService.createRecipe(recipeRequest))
                .thenThrow(ApiException.notFound("Insumo no encontrado"));

        assertThrows(ApiException.class, () -> recipeController.createRecipe(recipeRequest));
    }

    @Test
    @DisplayName("CH-M02-03: Obtener línea de receta")
    void testGetRecipe() {
        when(recipeService.getRecipe(1)).thenReturn(recipeResponse);

        RecipeResponse result = recipeController.getRecipe(1);

        assertNotNull(result);
        assertEquals(1, result.id());
        verify(recipeService).getRecipe(1);
    }

    @Test
    @DisplayName("CH-M02-03: Listar recetas por producto")
    void testListRecipesByProduct() {
        when(recipeService.listRecipesByProduct(1))
                .thenReturn(java.util.Collections.singletonList(recipeResponse));

        List<RecipeResponse> result = recipeController.listRecipesByProduct(1);

        assertFalse(result.isEmpty());
        assertEquals("Plato Compuesto", result.get(0).productName());
        verify(recipeService).listRecipesByProduct(1);
    }

    @Test
    @DisplayName("CH-M02-03: Actualizar línea de receta")
    void testUpdateRecipe() {
        when(recipeService.updateRecipe(1, recipeRequest)).thenReturn(recipeResponse);

        RecipeResponse result = recipeController.updateRecipe(1, recipeRequest);

        assertNotNull(result);
        assertEquals(BigDecimal.valueOf(200), result.quantity());
        verify(recipeService).updateRecipe(1, recipeRequest);
    }

    @Test
    @DisplayName("CH-M02-03: Eliminar línea de receta")
    void testDeleteRecipe() {
        when(recipeService.deleteRecipe(1))
                .thenReturn(new MessageResponse("Linea de receta eliminada correctamente"));

        MessageResponse result = recipeController.deleteRecipe(1);

        assertNotNull(result);
        assertTrue(result.message().contains("eliminada"));
        verify(recipeService).deleteRecipe(1);
    }
}
