package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.PromotionRequest;
import com.simesa.backend.dto.PromotionResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Promotion;
import com.simesa.backend.repository.PromotionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Gestión de promociones programadas (CH-M02-05, Could Have, RF-10).
 * Por defecto lista promociones activas y vigentes.
 */
@Service
public class PromotionService {

    private final PromotionRepository promotionRepository;

    public PromotionService(PromotionRepository promotionRepository) {
        this.promotionRepository = promotionRepository;
    }

    /**
     * Listar promociones. Por defecto activas y vigentes (hoy).
     * Filtros opcionales: isActive, targetType, targetId.
     */
    @Transactional(readOnly = true)
    public List<PromotionResponse> listPromotions(Boolean isActive, String targetType, Integer targetId) {
        LocalDate today = LocalDate.now();
        return promotionRepository.findAll().stream()
                .filter(p -> isActive == null ? p.getIsActive() : p.getIsActive().equals(isActive))
                .filter(p -> isActive == null || Boolean.TRUE.equals(isActive) ? isVigente(p, today) : true)
                .filter(p -> targetType == null || p.getTargetType().equalsIgnoreCase(targetType))
                .filter(p -> targetId == null || p.getTargetId().equals(targetId))
                .map(PromotionResponse::from)
                .toList();
    }

    private boolean isVigente(Promotion promotion, LocalDate today) {
        return !promotion.getStartDate().isAfter(today)
                && !promotion.getEndDate().isBefore(today);
    }

    /** Obtener promoción por id (404 si no existe). */
    @Transactional(readOnly = true)
    public PromotionResponse getPromotion(Integer id) {
        Promotion promotion = promotionRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Promoción no encontrada"));
        return PromotionResponse.from(promotion);
    }

    /** Crear promoción. */
    @Transactional
    public PromotionResponse createPromotion(PromotionRequest request) {
        Promotion promotion = new Promotion();
        promotion.setName(request.name());
        promotion.setTargetType(request.targetType());
        promotion.setTargetId(request.targetId());
        promotion.setDiscountType(request.discountType());
        promotion.setDiscountValue(request.discountValue());
        promotion.setStartDate(request.startDate());
        promotion.setEndDate(request.endDate());
        promotion.setDaysOfWeek(request.daysOfWeek());
        promotion.setTimeStart(request.timeStart());
        promotion.setTimeEnd(request.timeEnd());
        promotion.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        try {
            Promotion saved = promotionRepository.saveAndFlush(promotion);
            return PromotionResponse.from(saved);
        } catch (Exception e) {
            throw ApiException.conflict("Conflicto de integridad al crear la promoción");
        }
    }

    /** Actualizar promoción. */
    @Transactional
    public PromotionResponse updatePromotion(Integer id, PromotionRequest request) {
        Promotion promotion = promotionRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Promoción no encontrada"));
        promotion.setName(request.name());
        promotion.setTargetType(request.targetType());
        promotion.setTargetId(request.targetId());
        promotion.setDiscountType(request.discountType());
        promotion.setDiscountValue(request.discountValue());
        promotion.setStartDate(request.startDate());
        promotion.setEndDate(request.endDate());
        promotion.setDaysOfWeek(request.daysOfWeek());
        promotion.setTimeStart(request.timeStart());
        promotion.setTimeEnd(request.timeEnd());
        promotion.setIsActive(request.isActive() == null ? promotion.getIsActive() : request.isActive());
        Promotion saved = promotionRepository.save(promotion);
        return PromotionResponse.from(saved);
    }

    /** Desactivar promoción (soft delete). */
    @Transactional
    public MessageResponse deactivatePromotion(Integer id) {
        Promotion promotion = promotionRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Promoción no encontrada"));
        promotion.setIsActive(Boolean.FALSE);
        promotionRepository.save(promotion);
        return new MessageResponse("Promoción desactivada correctamente");
    }
}
