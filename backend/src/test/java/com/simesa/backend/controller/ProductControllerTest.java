package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.ProductRequest;
import com.simesa.backend.dto.ProductResponse;
import com.simesa.backend.service.ProductService;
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
 * Pruebas de integración para ProductController (CH-M02-02, CH-M02-04).
 */
@ExtendWith(MockitoExtension.class)
public class ProductControllerTest {

    @Mock
    private ProductService productService;

    @InjectMocks
    private ProductController productController;

    private ProductRequest productRequest;
    private ProductResponse productResponse;

    @BeforeEach
    void setUp() {
        // ProductRequest record requiere: categoryId, name, description, basePrice,
        // isComposite, stockCurrent, destinationArea, isActive
        productRequest = new ProductRequest(1, "Hamburguesa", "Hamburguesa de res",
                BigDecimal.valueOf(150.00), false, BigDecimal.valueOf(10), "Cocina", true);

        // ProductResponse record requiere: id, categoryId, categoryName, name, description,
        // basePrice, isComposite, stockCurrent, destinationArea, isActive, available
        productResponse = new ProductResponse(1, 1, "Bebidas", "Hamburguesa", "Hamburguesa de res",
                BigDecimal.valueOf(150.00), false, BigDecimal.valueOf(10), "Cocina", true, true);
    }

    @Test
    @DisplayName("CH-M02-02: Listar productos")
    void testListProducts() {
        when(productService.listProducts(null, null, null, null, null))
                .thenReturn(java.util.Collections.singletonList(productResponse));

        List<ProductResponse> result = productController.listProducts(null, null, null, null, null);

        assertFalse(result.isEmpty());
        assertEquals("Hamburguesa", result.get(0).name());
        verify(productService).listProducts(null, null, null, null, null);
    }

    @Test
    @DisplayName("CH-M02-02: Listar productos disponibles (RF-09)")
    void testListProductsAvailable() {
        when(productService.listProducts(null, null, null, null, Boolean.TRUE))
                .thenReturn(java.util.Collections.singletonList(productResponse));

        List<ProductResponse> result = productController.listProducts(null, null, null, null, Boolean.TRUE);

        assertFalse(result.isEmpty());
        assertTrue(result.get(0).available());
        verify(productService).listProducts(null, null, null, null, Boolean.TRUE);
    }

    @Test
    @DisplayName("CH-M02-02: Obtener producto por id")
    void testGetProduct() {
        when(productService.getProduct(1)).thenReturn(productResponse);

        ProductResponse result = productController.getProduct(1);

        assertNotNull(result);
        assertEquals("Hamburguesa", result.name());
    }

    @Test
    @DisplayName("CH-M02-02: Crear producto")
    void testCreateProduct() {
        when(productService.createProduct(productRequest)).thenReturn(productResponse);

        ProductResponse result = productController.createProduct(productRequest);

        assertNotNull(result);
        assertEquals("Hamburguesa", result.name());
        verify(productService).createProduct(productRequest);
    }

    @Test
    @DisplayName("CH-M02-02: Actualizar producto")
    void testUpdateProduct() {
        when(productService.updateProduct(1, productRequest)).thenReturn(productResponse);

        ProductResponse result = productController.updateProduct(1, productRequest);

        assertNotNull(result);
        assertEquals("Hamburguesa", result.name());
        verify(productService).updateProduct(1, productRequest);
    }

    @Test
    @DisplayName("CH-M02-02: Desactivar producto")
    void testDeactivateProduct() {
        when(productService.deactivateProduct(1))
                .thenReturn(new MessageResponse("Producto desactivado correctamente"));

        MessageResponse result = productController.deactivateProduct(1);

        assertNotNull(result);
        assertTrue(result.message().contains("desactivado"));
        verify(productService).deactivateProduct(1);
    }

    @Test
    @DisplayName("CH-M02-04: Disponibilidad de producto simple con stock > 0 (RF-09)")
    void testProductAvailabilityWithStock() {
        when(productService.getProduct(1)).thenReturn(productResponse);

        ProductResponse result = productController.getProduct(1);

        assertTrue(result.available(), "Producto simple con stock > 0 debe reportarse disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Disponibilidad de producto simple con stock = 0 (RF-09)")
    void testProductAvailabilityWithZeroStock() {
        ProductResponse sinStock = new ProductResponse(1, 1, "Bebidas", "Hamburguesa",
                "Hamburguesa de res", BigDecimal.valueOf(150.00), false, BigDecimal.ZERO,
                "Cocina", true, false);
        when(productService.getProduct(1)).thenReturn(sinStock);

        ProductResponse result = productController.getProduct(1);

        assertFalse(result.available(), "Producto simple con stock = 0 no debe reportarse disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Disponibilidad de producto compuesto con insumos suficientes (RF-09)")
    void testProductCompositeAvailableWithSufficientIngredients() {
        ProductResponse compuesto = new ProductResponse(1, 1, "Bebidas", "Plato Compuesto",
                "Receta del dia", BigDecimal.valueOf(200.00), true, BigDecimal.ZERO,
                "Cocina", true, true);
        when(productService.getProduct(1)).thenReturn(compuesto);

        ProductResponse result = productController.getProduct(1);

        assertTrue(result.available(),
                "Producto compuesto con insumos suficientes debe reportarse disponible");
    }

    @Test
    @DisplayName("CH-M02-04: Disponibilidad de producto compuesto con insumos insuficientes (RF-09)")
    void testProductCompositeNotAvailableWithInsufficientIngredients() {
        ProductResponse compuesto = new ProductResponse(1, 1, "Bebidas", "Plato Compuesto",
                "Receta del dia", BigDecimal.valueOf(200.00), true, BigDecimal.ZERO,
                "Cocina", true, false);
        when(productService.getProduct(1)).thenReturn(compuesto);

        ProductResponse result = productController.getProduct(1);

        assertFalse(result.available(),
                "Producto compuesto con insumos insuficientes no debe reportarse disponible");
    }
}
