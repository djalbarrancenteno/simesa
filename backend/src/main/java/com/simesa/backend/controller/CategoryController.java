package com.simesa.backend.controller;

import com.simesa.backend.dto.CategoryRequest;
import com.simesa.backend.dto.CategoryResponse;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<CategoryResponse> listCategories(@RequestParam(required = false) Boolean includeInactive) {
        return categoryService.listCategories(includeInactive);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public CategoryResponse getCategory(@PathVariable Integer id) {
        return categoryService.getCategory(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return categoryService.createCategory(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public CategoryResponse updateCategory(@PathVariable Integer id,
                                           @Valid @RequestBody CategoryRequest request) {
        return categoryService.updateCategory(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deactivateCategory(@PathVariable Integer id) {
        return categoryService.deactivateCategory(id);
    }
}
