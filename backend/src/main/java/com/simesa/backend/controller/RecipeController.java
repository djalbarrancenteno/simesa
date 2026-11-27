package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.RecipeRequest;
import com.simesa.backend.dto.RecipeResponse;
import com.simesa.backend.service.RecipeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/recipes")
public class RecipeController {

    private final RecipeService recipeService;

    public RecipeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<RecipeResponse> listRecipes(@RequestParam(required = false) Integer productId,
                                            @RequestParam(required = false) Integer supplyId) {
        return recipeService.listRecipes(productId, supplyId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public RecipeResponse getRecipe(@PathVariable Integer id) {
        return recipeService.getRecipe(id);
    }

    @GetMapping("/product/{productId}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<RecipeResponse> listRecipesByProduct(@PathVariable Integer productId) {
        return recipeService.listRecipesByProduct(productId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public RecipeResponse createRecipe(@Valid @RequestBody RecipeRequest request) {
        return recipeService.createRecipe(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public RecipeResponse updateRecipe(@PathVariable Integer id,
                                       @Valid @RequestBody RecipeRequest request) {
        return recipeService.updateRecipe(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deleteRecipe(@PathVariable Integer id) {
        return recipeService.deleteRecipe(id);
    }
}
