package com.simesa.backend.service;

import com.simesa.backend.dto.ProductRequest;
import com.simesa.backend.dto.ProductResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Category;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para ProductService (CH-M02-02, CH-M02-04).
 */
@ExtendWith(MockitoExtension.class)
public class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private RecipeRepository recipeRepository;

    @InjectMocks
    private ProductService productService;

    private Product product;
    private Category category;
    private ProductRequest productRequest;

    @BeforeEach
    void setUp() {
        category = new Category();
        category.setId(1);
        category.setName("Bebidas");

        product = new Product();
        product.setId(1);
        product.setCategory(category);
        product.setName("Hamburguesa");
        product.setDescription("Hamburguesa de res");
        product.setBasePrice(BigDecimal.valueOf(150.00));
        product.setIsComposite(false);
        product.setStockCurrent(BigDecimal.valueOf(10));
        product.setIsActive(true);

        // ProductRequest record requiere: categoryId, name, description, basePrice,
        // isComposite, stockCurrent, destinationArea, isActive
        productRequest = new ProductRequest(1, "Hamburguesa", "Hamburguesa de res",
                BigDecimal.valueOf(150.00), false, BigDecimal.valueOf(10), "Cocina", true);
    }

    @Test
    @DisplayName("CH-M02-02: Crear producto simple")
    void testCreateProductSimple() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.saveAndFlush(any(Product.class))).thenReturn(product);
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        ProductResponse response = productService.createProduct(productRequest);

        assertNotNull(response);
        assertEquals("Hamburguesa", response.name());
        // Producto simple con stock 10 > 0 -> disponible (RF-09)
        assertTrue(response.available());
        verify(productRepository).saveAndFlush(any(Product.class));
    }

    @Test
    @DisplayName("CH-M02-02: Crear producto compuesto")
    void testCreateProductComposite() {
        Product compuesto = new Product();
        compuesto.setId(2);
        compuesto.setCategory(category);
        compuesto.setName("Plato Compuesto");
        compuesto.setIsComposite(true);
        compuesto.setStockCurrent(BigDecimal.ZERO);
        compuesto.setIsActive(true);

        ProductRequest compositeRequest = new ProductRequest(1, "Plato Compuesto", "Receta del dia",
                BigDecimal.valueOf(100.00), true, BigDecimal.ZERO, "Cocina", true);

        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.saveAndFlush(any(Product.class))).thenReturn(compuesto);
        when(productRepository.findById(2)).thenReturn(Optional.of(compuesto));
        when(recipeRepository.findByProductId(2)).thenReturn(Collections.emptyList());

        ProductResponse response = productService.createProduct(compositeRequest);

        assertNotNull(response);
        assertTrue(response.isComposite());
        // Producto compuesto sin recetas -> disponible por defecto (RF-09)
        assertTrue(response.available());
        verify(productRepository).saveAndFlush(any(Product.class));
    }

    @Test
    @DisplayName("CH-M02-04: Producto simple disponible si stock > 0")
    void testProductAvailabilityWithStock() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        boolean available = productService.isProductAvailable(1, 1);

        assertTrue(available, "Producto simple con stock > 0 deberia estar disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Producto simple NO disponible si stock = 0")
    void testProductAvailabilityWithZeroStock() {
        product.setStockCurrent(BigDecimal.ZERO);
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        boolean available = productService.isProductAvailable(1, 1);

        assertFalse(available, "Producto simple con stock = 0 no deberia estar disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Producto compuesto disponible si todos los insumos tienen stock")
    void testProductCompositeAvailableWithSufficientStock() {
        product.setIsComposite(true);
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(recipeRepository.findByProductId(1))
                .thenReturn(Collections.emptyList()); // Sin recetas -> disponible por defecto

        boolean available = productService.isProductAvailable(1, 1);

        assertTrue(available, "Producto compuesto sin recetas deberia estar disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Producto compuesto NO disponible si un insumo tiene stock insuficiente")
    void testProductCompositeNotAvailableWithInsufficientStock() {
        product.setIsComposite(true);
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        // Crear una receta con un insumo que tiene stock insuficiente
        Supply supply = new Supply();
        supply.setId(1);
        supply.setName("Pechuga de Pollo");
        supply.setStockCurrent(BigDecimal.valueOf(5)); // Solo 5 unidades

        Recipe recipe = new Recipe();
        recipe.setId(1);
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(BigDecimal.valueOf(10)); // Se necesitan 10

        when(recipeRepository.findByProductId(1))
                .thenReturn(Collections.singletonList(recipe));

        boolean available = productService.isProductAvailable(1, 1);

        assertFalse(available, "Producto compuesto con insumo con stock insuficiente no deberia estar disponible");
    }

    @Test
    @DisplayName("CH-M02-02: Obtener producto por id")
    void testGetProduct() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        ProductResponse response = productService.getProduct(1);

        assertNotNull(response);
        assertEquals("Hamburguesa", response.name());
        assertEquals("Bebidas", response.categoryName());
    }

    @Test
    @DisplayName("CH-M02-02: Obtener producto NO existente")
    void testGetProductNotFound() {
        when(productRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(ApiException.class, () -> productService.getProduct(1));
    }

    @Test
    @DisplayName("CH-M02-02: Actualizar producto")
    void testUpdateProduct() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.save(any(Product.class))).thenReturn(product);

        ProductResponse response = productService.updateProduct(1, productRequest);

        assertNotNull(response);
        assertEquals("Hamburguesa", response.name());
        verify(productRepository).save(any(Product.class));
    }

    @Test
    @DisplayName("CH-M02-02: Desactivar producto")
    void testDeactivateProduct() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        productService.deactivateProduct(1);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertEquals(Boolean.FALSE, captor.getValue().getIsActive());
    }
}
