package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gestión de productos y control dinámico de disponibilidad (CH-M02-02, CH-M02-03,
 * CH-M02-04, RF-07, RF-09).
 * <p>
 * (M4) La disponibilidad descuenta el stock reservado por comandas en curso
 * (RF-09 / RN-05, {@code MODULO4_BACKEND_SPEC.md §6.3}): con cero reservas el cálculo
 * es idéntico al de M2 (retrocompatible).
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final RecipeRepository recipeRepository;
    private final SupplyReservationRepository supplyReservationRepository;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          RecipeRepository recipeRepository,
                          SupplyReservationRepository supplyReservationRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.recipeRepository = recipeRepository;
        this.supplyReservationRepository = supplyReservationRepository;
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
     *       {@code supply.stock_current − reservasActivas(supply) >= recipe.quantity * cantidad}.</li>
     *   <li>Producto simple: disponible si {@code stock_current > 0}.</li>
     * </ul>
     * <p>
     * (M4) Firma pública intacta: delega en la sobrecarga con reservas activas
     * ({@code MODULO4_BACKEND_SPEC.md §6.3}); con cero reservas se comporta exactamente
     * como en M2 (retrocompatible con las pruebas M2/M3).
     */
    @Transactional(readOnly = true)
    public boolean isProductAvailable(Integer productId, Integer quantity) {
        return isProductAvailable(productId, quantity, null);
    }

    /**
     * (M4) Disponibilidad descontando el stock reservado por comandas en curso
     * (RF-09 / RN-05 online, {@code MODULO4_BACKEND_SPEC.md §6.3}):
     * <ul>
     *   <li>Compuesto: para cada línea de receta exige
     *       {@code supply.stockCurrent − (reservedActive(supplyId) − filas propias del ítem excluido)
     *       ≥ recipe.quantity × quantity}. La exclusión de las filas propias
     *       ({@code excludeOrderItemId}) da idempotencia a toda re-validación de un ítem cuyas
     *       filas van a reemplazarse, no sumarse (justificación §11.19).</li>
     *   <li>Simple: disponible si {@code stock_current > 0} (regla M2, sin cambios).</li>
     * </ul>
     * La usan las rutas que re-validan un ítem que ya tiene filas propias (transmisión y
     * aumento de cantidad, §4.4.1 / §4.4.5).
     */
    @Transactional(readOnly = true)
    public boolean isProductAvailable(Integer productId, Integer quantity, Integer excludeOrderItemId) {
        Product product = findProduct(productId);
        BigDecimal qty = quantity == null ? BigDecimal.ONE : BigDecimal.valueOf(quantity);

        if (Boolean.TRUE.equals(product.getIsComposite())) {
            List<Recipe> recipes = recipeRepository.findByProductId(productId);
            for (Recipe recipe : recipes) {
                Supply supply = recipe.getSupply();
                BigDecimal stock = supply.getStockCurrent() == null ? BigDecimal.ZERO : supply.getStockCurrent();
                BigDecimal reserved = reservedActive(supply.getId());
                if (excludeOrderItemId != null) {
                    // Exclusión de las filas propias del ítem (idempotencia de la fórmula, §6.3).
                    for (SupplyReservation own : supplyReservationRepository.findByOrderItemId(excludeOrderItemId)) {
                        if (own.getSupply() != null && own.getSupply().getId().equals(supply.getId())) {
                            reserved = reserved.subtract(own.getQuantity() == null
                                    ? BigDecimal.ZERO
                                    : own.getQuantity());
                        }
                    }
                }
                BigDecimal disponible = stock.subtract(reserved);
                BigDecimal necesario = recipe.getQuantity().multiply(qty);
                if (disponible.compareTo(necesario) < 0) {
                    return false;
                }
            }
            return true;
        } else {
            BigDecimal stock = product.getStockCurrent() == null ? BigDecimal.ZERO : product.getStockCurrent();
            return stock.compareTo(BigDecimal.ZERO) > 0;
        }
    }

    /**
     * Stock reservado activo de un insumo: {@code Σ quantity} de sus filas de reserva
     * (todas las filas existentes están activas, §2.5 / §11.7).
     */
    private BigDecimal reservedActive(Integer supplyId) {
        BigDecimal reserved = supplyReservationRepository.reservedActive(supplyId);
        return reserved == null ? BigDecimal.ZERO : reserved;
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
        // (M4) Cadena de default del área de destino: request → categoría → "Cocina"
        // (RF-18, MODULO4_BACKEND_SPEC.md §4.4.6); el default M2 queda preservado.
        product.setDestinationArea(resolveDestinationArea(request.destinationArea(), category));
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
        // (M4) Cadena de default del área de destino: request → categoría → "Cocina"
        // (RF-18, MODULO4_BACKEND_SPEC.md §4.4.6); el default M2 queda preservado.
        product.setDestinationArea(resolveDestinationArea(request.destinationArea(), category));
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

    /**
     * Resuelve el área de despacho del producto (RF-18, {@code MODULO4_BACKEND_SPEC.md §4.4.6}):
     * {@code request.destinationArea != null} ? la del request :
     * ({@code category.destinationArea != null} ? la de la categoría : {@code "Cocina"}).
     * No se valida contra {@code preparation_areas} (decisión §11.3) y los ítems existentes
     * nunca se recalculan (doctrina de snapshot).
     */
    private String resolveDestinationArea(String requestDestinationArea, Category category) {
        if (requestDestinationArea != null) {
            return requestDestinationArea;
        }
        if (category != null && category.getDestinationArea() != null) {
            return category.getDestinationArea();
        }
        return "Cocina";
    }
}
