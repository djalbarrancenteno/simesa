package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.RecipeRequest;
import com.simesa.backend.dto.RecipeResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Supply;
import com.simesa.backend.repository.ProductRepository;
import com.simesa.backend.repository.RecipeRepository;
import com.simesa.backend.repository.SupplyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gestión de líneas de receta de productos compuestos (CH-M02-03, RF-08).
 */
@Service
public class RecipeService {

    private final RecipeRepository recipeRepository;
    private final ProductRepository productRepository;
    private final SupplyRepository supplyRepository;

    public RecipeService(RecipeRepository recipeRepository,
                         ProductRepository productRepository,
                         SupplyRepository supplyRepository) {
        this.recipeRepository = recipeRepository;
        this.productRepository = productRepository;
        this.supplyRepository = supplyRepository;
    }

    /** Listar líneas de receta con filtros opcionales por producto e insumo. */
    @Transactional(readOnly = true)
    public List<RecipeResponse> listRecipes(Integer productId, Integer supplyId) {
        List<Recipe> recipes;
        if (productId != null && supplyId != null) {
            recipes = recipeRepository.findByProductIdAndSupplyId(productId, supplyId);
        } else if (productId != null) {
            recipes = recipeRepository.findByProductId(productId);
        } else if (supplyId != null) {
            recipes = recipeRepository.findBySupplyId(supplyId);
        } else {
            recipes = recipeRepository.findAll();
        }
        return recipes.stream().map(RecipeResponse::from).toList();
    }

    /** Obtener línea de receta por id (404 si no existe). */
    @Transactional(readOnly = true)
    public RecipeResponse getRecipe(Integer id) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Línea de receta no encontrada"));
        return RecipeResponse.from(recipe);
    }

    /** Todas las recetas de un producto compuesto. */
    @Transactional(readOnly = true)
    public List<RecipeResponse> listRecipesByProduct(Integer productId) {
        if (!productRepository.existsById(productId)) {
            throw ApiException.notFound("Producto no encontrado");
        }
        return recipeRepository.findByProductId(productId).stream()
                .map(RecipeResponse::from)
                .toList();
    }

    /** Crear línea de receta. Producto e insumo deben existir. Al crear, se deduce automáticamente el stock del insumo. */
    @Transactional
    public RecipeResponse createRecipe(RecipeRequest request) {
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado"));
        Supply supply = supplyRepository.findById(request.supplyId())
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));

        // Verificar stock suficiente y deducir automáticamente
        BigDecimal currentStock = supply.getStockCurrent();
        BigDecimal quantity = request.quantity();
        if (currentStock.compareTo(quantity) < 0) {
            throw ApiException.notEnoughStock("Insumo " + supply.getName() + " stock actual " + currentStock + ", requerido " + quantity);
        }
        supply.setStockCurrent(currentStock.subtract(quantity));
        supplyRepository.save(supply);

        Recipe recipe = new Recipe();
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(quantity);
        Recipe saved = recipeRepository.saveAndFlush(recipe);
        return RecipeResponse.from(saved);
    }

    /** Actualizar cantidad de línea de receta. Actualiza el stock del insumo ajustando la diferencia. */
    @Transactional
    public RecipeResponse updateRecipe(Integer id, RecipeRequest request) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Línea de receta no encontrada"));

        // Devolver stock anterior al insumo si existía
        Supply oldSupply = recipe.getSupply();
        if (oldSupply != null) {
            BigDecimal currentStock = oldSupply.getStockCurrent();
            oldSupply.setStockCurrent(currentStock.add(recipe.getQuantity()));
            supplyRepository.save(oldSupply);
        }

        // Cargar nuevo producto e insumo
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado"));
        Supply newSupply = supplyRepository.findById(request.supplyId())
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));

        // Verificar stock suficiente y deducir automáticamente
        BigDecimal currentStock = newSupply.getStockCurrent();
        BigDecimal newQuantity = request.quantity();
        if (currentStock.compareTo(newQuantity) < 0) {
            throw ApiException.notEnoughStock("Insumo " + newSupply.getName() + " stock actual " + currentStock + ", requerido " + newQuantity);
        }
        newSupply.setStockCurrent(currentStock.subtract(newQuantity));
        supplyRepository.save(newSupply);

        recipe.setProduct(product);
        recipe.setSupply(newSupply);
        recipe.setQuantity(newQuantity);
        Recipe saved = recipeRepository.save(recipe);
        return RecipeResponse.from(saved);
    }

    /** Eliminar línea de receta. Restaura el stock del insumo. */
    @Transactional
    public MessageResponse deleteRecipe(Integer id) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Línea de receta no encontrada"));

        Supply supply = recipe.getSupply();
        if (supply != null) {
            BigDecimal currentStock = supply.getStockCurrent();
            supply.setStockCurrent(currentStock.add(recipe.getQuantity()));
            supplyRepository.save(supply);
        }

        recipeRepository.delete(recipe);
        return new MessageResponse("Línea de receta eliminada correctamente");
    }

    /** Deduir automáticamente el stock de insumos al procesar un producto compuesto.
     *  Para cada línea de receta del producto, se resta la cantidad requerida multiplicada por la cantidad pedida.
     *  Lanza ApiException si no hay suficiente stock en algún insumo.
     *  CH-M02-09: deducción automática de existencias al pasar pedidos a "En Preparación". */
    @Transactional
    public void deductStockForCompositeProduct(Integer productId, BigDecimal quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado"));

        if (!product.getIsComposite()) {
            throw ApiException.badRequest("El producto " + product.getName() + " no es un compuesto con receta");
        }

        List<Recipe> recipes = recipeRepository.findByProductId(productId);

        for (Recipe recipe : recipes) {
            Supply supply = recipe.getSupply();
            if (supply == null) {
                throw ApiException.notFound("Insumo no asociado a la línea de receta id=" + recipe.getId());
            }

            // Cantidad total requerida = cantidad por receta * cantidad de productos pedidos
            BigDecimal totalRequired = recipe.getQuantity().multiply(quantity);

            BigDecimal currentStock = supply.getStockCurrent();
            if (currentStock.compareTo(totalRequired) < 0) {
                throw ApiException.notEnoughStock("Insumo " + supply.getName() + " stock actual " + currentStock + ", requerido " + totalRequired);
            }

            supply.setStockCurrent(currentStock.subtract(totalRequired));
            supplyRepository.save(supply);
        }
    }
}
