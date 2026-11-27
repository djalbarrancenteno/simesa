package com.simesa.backend.service;

import com.simesa.backend.dto.ProductRequest;
import com.simesa.backend.dto.ProductResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Category;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.SupplyReservation;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyReservationRepository;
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

    // (M4) Dependencia nueva del constructor 4-args de ProductService: disponibilidad
    // descontando reservas activas (MODULO4_BACKEND_SPEC.md §6.3).
    @Mock
    private SupplyReservationRepository supplyReservationRepository;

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

    // ------------------------------------------------------------------
    // (M4) Fase 4.1 - Disponibilidad con reservas activas: P-01..P-05
    // (MODULO4_BACKEND_SPEC.md §9.1 / §6.3) y default de destinationArea (§4.4.6).
    // ------------------------------------------------------------------

    private Supply supplyWithStock(int id, String stock) {
        Supply supply = new Supply();
        supply.setId(id);
        supply.setName("Insumo " + id);
        supply.setStockCurrent(new BigDecimal(stock));
        return supply;
    }

    private Recipe recipeOf(Supply supply, String quantity) {
        Recipe recipe = new Recipe();
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(new BigDecimal(quantity));
        return recipe;
    }

    @Test
    @DisplayName("P-01: compuesto stock 10, reservas activas 6, pide 5 ⇒ no disponible (10 - 6 < 5)")
    void testCompositeAvailabilityWithActiveReservationsInsufficient() {
        product.setIsComposite(true);
        Supply pollo = supplyWithStock(1, "10");
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(recipeRepository.findByProductId(1)).thenReturn(List.of(recipeOf(pollo, "1")));
        when(supplyReservationRepository.reservedActive(1)).thenReturn(new BigDecimal("6"));

        boolean available = productService.isProductAvailable(1, 5);

        assertFalse(available, "stock 10 − reservas 6 = 4 < 5 ⇒ no disponible (RF-09 / RN-05)");
    }

    @Test
    @DisplayName("P-02: compuesto stock 10, reservas activas 6, pide 4 ⇒ disponible (10 - 6 ≥ 4)")
    void testCompositeAvailabilityWithActiveReservationsEnough() {
        product.setIsComposite(true);
        Supply pollo = supplyWithStock(1, "10");
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(recipeRepository.findByProductId(1)).thenReturn(List.of(recipeOf(pollo, "1")));
        when(supplyReservationRepository.reservedActive(1)).thenReturn(new BigDecimal("6"));

        boolean available = productService.isProductAvailable(1, 4);

        assertTrue(available, "stock 10 − reservas 6 = 4 ≥ 4 ⇒ disponible");
    }

    @Test
    @DisplayName("P-03: con cero reservas la formula se reduce a la de M2 (retrocompatible)")
    void testCompositeAvailabilityWithZeroReservationsBehavesAsM2() {
        product.setIsComposite(true);
        Supply pollo = supplyWithStock(1, "5");
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(recipeRepository.findByProductId(1)).thenReturn(List.of(recipeOf(pollo, "10")));
        when(supplyReservationRepository.reservedActive(1)).thenReturn(BigDecimal.ZERO);

        assertFalse(productService.isProductAvailable(1, 1),
                "sin reservas activas el cálculo es idéntico al de M2 (5 < 10)");
        // El caso compuesto sin filas (reservedActive null → 0) ya lo cubren las pruebas M2
        // existentes, que siguen en verde (§6.3 retrocompatibilidad).
    }

    @Test
    @DisplayName("P-04: producto simple sin cambios: stockCurrent > 0 y sin consultar reservas")
    void testSimpleAvailabilityIgnoresReservations() {
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        assertTrue(productService.isProductAvailable(1, 1));
        product.setStockCurrent(BigDecimal.ZERO);
        assertFalse(productService.isProductAvailable(1, 1));
        // los simples se controlan sobre products.stock_current: jamás consultan reservas (§6.3)
        verifyNoInteractions(supplyReservationRepository);
    }

    @Test
    @DisplayName("P-05: la sobrecarga con excludeOrderItemId no descuenta las filas propias del item")
    void testAvailabilityExclusionOfOwnReservationRows() {
        product.setIsComposite(true);
        Supply pollo = supplyWithStock(1, "10");
        SupplyReservation ownRow = new SupplyReservation();
        ownRow.setSupply(pollo);
        ownRow.setQuantity(new BigDecimal("4"));
        when(productRepository.findById(1)).thenReturn(Optional.of(product));
        when(recipeRepository.findByProductId(1)).thenReturn(List.of(recipeOf(pollo, "3")));
        when(supplyReservationRepository.reservedActive(1)).thenReturn(new BigDecimal("6"));
        when(supplyReservationRepository.findByOrderItemId(300)).thenReturn(List.of(ownRow));

        // Sin exclusión: 10 − 6 = 4 < 3 × 2 ⇒ no disponible
        assertFalse(productService.isProductAvailable(1, 2));
        // Con exclusión de las filas propias: 10 − (6 − 4) = 8 ≥ 6 ⇒ disponible (idempotencia)
        assertTrue(productService.isProductAvailable(1, 2, 300));
    }

    @Test
    @DisplayName("M4 §4.4.6: sin destinationArea en el request, el producto toma el area de la categoria")
    void testCreateProductDestinationAreaFallsBackToCategory() {
        category.setDestinationArea("Barra");
        ProductRequest request = new ProductRequest(1, "Jugo de Mora", null, BigDecimal.TEN, true,
                BigDecimal.ZERO, null, true);
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product saved = inv.getArgument(0);
            saved.setId(1);
            return saved;
        });
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        productService.createProduct(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).saveAndFlush(captor.capture());
        assertEquals("Barra", captor.getValue().getDestinationArea());
    }

    @Test
    @DisplayName("M4 §4.4.6: el destinationArea del request gana sobre la categoria y el default M2 se preserva")
    void testCreateProductDestinationAreaRequestWinsAndDefaultPreserved() {
        category.setDestinationArea("Barra");
        ProductRequest explicitRequest = new ProductRequest(1, "Jugo de Mora", null, BigDecimal.TEN, true,
                BigDecimal.ZERO, "Cocina", true);
        ProductRequest noAreaRequest = new ProductRequest(1, "Jugo de Mora", null, BigDecimal.TEN, true,
                BigDecimal.ZERO, null, true);
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product saved = inv.getArgument(0);
            saved.setId(1);
            return saved;
        });
        when(productRepository.findById(1)).thenReturn(Optional.of(product));

        productService.createProduct(explicitRequest);

        // categoria sin area asignada: el default M2 «Cocina» queda preservado
        category.setDestinationArea(null);
        productService.createProduct(noAreaRequest);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository, times(2)).saveAndFlush(captor.capture());
        assertEquals("Cocina", captor.getAllValues().get(0).getDestinationArea());
        assertEquals("Cocina", captor.getAllValues().get(1).getDestinationArea());
    }
}
