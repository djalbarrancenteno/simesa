package com.simesa.backend.service;

import com.simesa.backend.dto.RecipeRequest;
import com.simesa.backend.dto.RecipeResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para RecipeService (CH-M02-03, RF-08).
 */
@ExtendWith(MockitoExtension.class)
class RecipeServiceTest {

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private SupplyRepository supplyRepository;

    @InjectMocks
    private RecipeService recipeService;

    private Recipe recipe;
    private RecipeRequest recipeRequest;
    private Product product;
    private Supply supply;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setId(1);
        product.setName("Plato Compuesto");
        product.setIsComposite(true);

        supply = new Supply();
        supply.setId(1);
        supply.setName("Pechuga de Pollo");
        supply.setStockCurrent(BigDecimal.valueOf(500));

        recipe = new Recipe();
        recipe.setId(1);
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(BigDecimal.valueOf(200));

        // RecipeRequest record requiere: productId, supplyId, quantity
        recipeRequest = new RecipeRequest(1, 1, BigDecimal.valueOf(200));
    }

    @Test
    @DisplayName("CH-M02-03: Crear linea de receta")
    void testCreateRecipe() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(recipeRepository.saveAndFlush(any(Recipe.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RecipeResponse response = recipeService.createRecipe(recipeRequest);

        assertNotNull(response);
        assertEquals("Pechuga de Pollo", response.supplyName());
        assertEquals(BigDecimal.valueOf(200), response.quantity());
        verify(recipeRepository).saveAndFlush(any(Recipe.class));

        // El stock del insumo se deduce automaticamente: 500 - 200 = 300
        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        assertEquals(BigDecimal.valueOf(300), captor.getValue().getStockCurrent());
    }

    @Test
    @DisplayName("CH-M02-03: Crear linea de receta - producto no encontrado")
    void testCreateRecipeProductNotFound() {
        when(productRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> recipeService.createRecipe(recipeRequest));

        assertTrue(ex.getMessage().contains("Producto no encontrado"));
    }

    @Test
    @DisplayName("CH-M02-03: Crear linea de receta - insumo no encontrado")
    void testCreateRecipeSupplyNotFound() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(supplyRepository.findById(1)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> recipeService.createRecipe(recipeRequest));

        assertTrue(ex.getMessage().contains("Insumo no encontrado"));
    }

    @Test
    @DisplayName("CH-M02-03: Crear linea de receta - stock insuficiente")
    void testCreateRecipeNotEnoughStock() {
        supply.setStockCurrent(BigDecimal.valueOf(50)); // Requiere 200
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));

        assertThrows(ApiException.class, () -> recipeService.createRecipe(recipeRequest));

        verify(supplyRepository, never()).save(any(Supply.class));
        verify(recipeRepository, never()).saveAndFlush(any(Recipe.class));
    }

    @Test
    @DisplayName("CH-M02-03: Obtener linea de receta por id")
    void testGetRecipe() {
        when(recipeRepository.findById(1)).thenReturn(Optional.of(recipe));

        RecipeResponse response = recipeService.getRecipe(1);

        assertNotNull(response);
        assertEquals(1, response.id());
        assertEquals("Pechuga de Pollo", response.supplyName());
    }

    @Test
    @DisplayName("CH-M02-03: Obtener linea de receta NO existente")
    void testGetRecipeNotFound() {
        when(recipeRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(ApiException.class, () -> recipeService.getRecipe(1));
    }

    @Test
    @DisplayName("CH-M02-03: Listar todas las lineas de receta")
    void testListRecipes() {
        when(recipeRepository.findAll()).thenReturn(Collections.singletonList(recipe));

        List<RecipeResponse> responses = recipeService.listRecipes(null, null);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
    }

    @Test
    @DisplayName("CH-M02-03: Listar recetas por producto")
    void testListRecipesByProduct() {
        when(productRepository.existsById(1)).thenReturn(true);
        when(recipeRepository.findByProductId(1))
                .thenReturn(Collections.singletonList(recipe));

        List<RecipeResponse> responses = recipeService.listRecipesByProduct(1);

        assertFalse(responses.isEmpty());
        assertEquals(1, responses.size());
    }

    @Test
    @DisplayName("CH-M02-03: Actualizar linea de receta")
    void testUpdateRecipe() {
        supply.setStockCurrent(BigDecimal.valueOf(500));
        when(recipeRepository.findById(1)).thenReturn(Optional.of(recipe));
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(supplyRepository.findById(1)).thenReturn(Optional.of(supply));
        when(recipeRepository.save(any(Recipe.class))).thenReturn(recipe);

        RecipeResponse response = recipeService.updateRecipe(1, recipeRequest);

        assertNotNull(response);
        assertEquals(BigDecimal.valueOf(200), response.quantity());
        verify(recipeRepository).save(any(Recipe.class));
    }

    @Test
    @DisplayName("CH-M02-03: Eliminar linea de receta restaurando stock")
    void testDeleteRecipe() {
        when(recipeRepository.findById(1)).thenReturn(Optional.of(recipe));

        recipeService.deleteRecipe(1);

        // El stock del insumo se restaura: 500 + 200 = 700
        ArgumentCaptor<Supply> captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyRepository).save(captor.capture());
        assertEquals(BigDecimal.valueOf(700), captor.getValue().getStockCurrent());

        verify(recipeRepository).delete(recipe);
    }
}
