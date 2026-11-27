package com.simesa.backend.dto;

import com.simesa.backend.model.Recipe;

import java.math.BigDecimal;

/**
 * Respuesta de línea de receta (CH-M02-03).
 */
public record RecipeResponse(
        Integer id,
        Integer productId,
        String productName,
        Integer supplyId,
        String supplyName,
        BigDecimal quantity) {

    public static RecipeResponse from(Recipe recipe) {
        return new RecipeResponse(
                recipe.getId(),
                recipe.getProduct().getId(),
                recipe.getProduct().getName(),
                recipe.getSupply().getId(),
                recipe.getSupply().getName(),
                recipe.getQuantity());
    }
}
