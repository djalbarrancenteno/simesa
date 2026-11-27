package com.simesa.backend.repository;

import com.simesa.backend.model.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/**
 * Repositorio de la entidad {@link Promotion} (tabla {@code promotions}).
 * M�todos de consulta por estado activo, tipo de objetivo y vigencia.
 */
@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Integer> {

    List<Promotion> findByIsActiveTrue();

    List<Promotion> findByTargetTypeAndTargetIdAndIsActiveTrue(String targetType, Integer targetId);

    List<Promotion> findByIsActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            Boolean isActive, LocalDate startDate, LocalDate endDate);
}
