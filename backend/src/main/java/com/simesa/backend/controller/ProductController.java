package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.ProductRequest;
import com.simesa.backend.dto.ProductResponse;
import com.simesa.backend.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<ProductResponse> listProducts(@RequestParam(required = false) Integer categoryId,
                                              @RequestParam(required = false) Boolean isComposite,
                                              @RequestParam(required = false) String destinationArea,
                                              @RequestParam(required = false) Boolean isActive,
                                              @RequestParam(required = false) Boolean available) {
        return productService.listProducts(categoryId, isComposite, destinationArea, isActive, available);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public ProductResponse getProduct(@PathVariable Integer id) {
        return productService.getProduct(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ProductResponse createProduct(@Valid @RequestBody ProductRequest request) {
        return productService.createProduct(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public ProductResponse updateProduct(@PathVariable Integer id,
                                         @Valid @RequestBody ProductRequest request) {
        return productService.updateProduct(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deactivateProduct(@PathVariable Integer id) {
        return productService.deactivateProduct(id);
    }
}
