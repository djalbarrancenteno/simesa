package com.simesa.backend.controller;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.PromotionRequest;
import com.simesa.backend.dto.PromotionResponse;
import com.simesa.backend.service.PromotionService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/promotions")
public class PromotionController {

    private final PromotionService promotionService;

    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public List<PromotionResponse> listPromotions(@RequestParam(required = false) Boolean isActive,
                                                  @RequestParam(required = false) String targetType,
                                                  @RequestParam(required = false) Integer targetId) {
        return promotionService.listPromotions(isActive, targetType, targetId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_admin','ROLE_waiter','ROLE_kitchen','ROLE_cashier')")
    public PromotionResponse getPromotion(@PathVariable Integer id) {
        return promotionService.getPromotion(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public PromotionResponse createPromotion(@Valid @RequestBody PromotionRequest request) {
        return promotionService.createPromotion(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public PromotionResponse updatePromotion(@PathVariable Integer id,
                                             @Valid @RequestBody PromotionRequest request) {
        return promotionService.updatePromotion(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse deactivatePromotion(@PathVariable Integer id) {
        return promotionService.deactivatePromotion(id);
    }
}
