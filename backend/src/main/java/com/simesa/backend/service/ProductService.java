package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gestión de productos y control dinámico de disponibilidad (CH-M02-02, CH-M02-03,
 * CH-M02-04, RF-07, RF-09).
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final RecipeRepository recipeRepository;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          RecipeRepository recipeRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.recipeRepository = recipeRepository;
    }

    /**
     * Listar productos con filtros opcionales. {@code available=true} filtra por
     * disponibilidad dinámica (RF-09).
     */
    @Transactional(readOnly = true)
    public List<ProductResponse> listProducts(Integer categoryId,
                                              Boolean isComposite,
                                              String destinationArea,
                                              Boolean isActive,
                                              Boolean available) {
        List<ProductResponse> responses = productRepository.findAll().stream()
                .filter(p -> categoryId == null || p.getCategory().getId().equals(categoryId))
                .filter(p -> isComposite == null || p.getIsComposite().equals(isComposite))
                .filter(p -> destinationArea == null
                        || p.getDestinationArea().equalsIgnoreCase(destinationArea))
                .filter(p -> isActive == null || p.getIsActive().equals(isActive))
                .map(p -> ProductResponse.from(p, isProductAvailable(p.getId(), 1)))
                .toList();

        if (Boolean.TRUE.equals(available)) {
            return responses.stream()
                    .filter(ProductResponse::available)
                    .toList();
        }
        return responses;
    }

    /** Obtener producto por id (404 si no existe). Incluye disponibilidad dinámica. */
    @Transactional(readOnly = true)
    public ProductResponse getProduct(Integer id) {
        Product product = findProduct(id);
        return ProductResponse.from(product, isProductAvailable(id, 1));
    }

    /**
     * RF-09 - Control dinámico de disponibilidad.
     * <ul>
     *   <li>Producto compuesto: disponible si para cada línea de receta,
     *       {@code supply.stock_current >= recipe.quantity * cantidad}.</li>
     *   <li>Producto simple: disponible si {@code stock_current > 0}.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public boolean isProductAvailable(Integer productId, Integer quantity) {
        Product product = findProduct(productId);
        BigDecimal qty = quantity == null ? BigDecimal.ONE : BigDecimal.valueOf(quantity);

        if (Boolean.TRUE.equals(product.getIsComposite())) {
            List<Recipe> recipes = recipeRepository.findByProductId(productId);
            for (Recipe recipe : recipes) {
                Supply supply = recipe.getSupply();
                BigDecimal stock = supply.getStockCurrent() == null ? BigDecimal.ZERO : supply.getStockCurrent();
                BigDecimal necesario = recipe.getQuantity().multiply(qty);
                if (stock.compareTo(necesario) < 0) {
                    return false;
                }
            }
            return true;
        } else {
            BigDecimal stock = product.getStockCurrent() == null ? BigDecimal.ZERO : product.getStockCurrent();
            return stock.compareTo(BigDecimal.ZERO) > 0;
        }
    }

    /** Crear producto. La categoría debe existir. */
    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada"));
        Product product = new Product();
        product.setCategory(category);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setBasePrice(request.basePrice());
        product.setIsComposite(request.isComposite() == null ? Boolean.FALSE : request.isComposite());
        product.setStockCurrent(request.stockCurrent() == null ? BigDecimal.ZERO : request.stockCurrent());
        product.setDestinationArea(request.destinationArea() == null ? "Cocina" : request.destinationArea());
        product.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        try {
            Product saved = productRepository.saveAndFlush(product);
            return ProductResponse.from(saved, isProductAvailable(saved.getId(), 1));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Conflicto de integridad al crear el producto");
        }
    }

    /** Actualizar producto. La categoría debe existir. */
    @Transactional
    public ProductResponse updateProduct(Integer id, ProductRequest request) {
        Product product = findProduct(id);
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada"));
        product.setCategory(category);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setBasePrice(request.basePrice());
        product.setIsComposite(request.isComposite() == null ? product.getIsComposite() : request.isComposite());
        product.setStockCurrent(request.stockCurrent() == null ? product.getStockCurrent() : request.stockCurrent());
        product.setDestinationArea(request.destinationArea() == null ? product.getDestinationArea()
                : request.destinationArea());
        product.setIsActive(request.isActive() == null ? product.getIsActive() : request.isActive());
        Product saved = productRepository.save(product);
        return ProductResponse.from(saved, isProductAvailable(saved.getId(), 1));
    }

    /** Desactivar producto (soft delete). */
    @Transactional
    public MessageResponse deactivateProduct(Integer id) {
        Product product = findProduct(id);
        product.setIsActive(Boolean.FALSE);
        productRepository.save(product);
        return new MessageResponse("Producto desactivado correctamente");
    }

    private Product findProduct(Integer id) {
        return productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado"));
    }
}
