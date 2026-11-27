package com.simesa.backend.repository;

import com.simesa.backend.model.InventoryAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Repositorio de la entidad {@link InventoryAdjustment} (tabla {@code inventory_adjustments}).
 * M�todos de consulta por insumo, usuario, tipo de ajuste y rango de fechas.
 */
@Repository
public interface InventoryAdjustmentRepository extends JpaRepository<InventoryAdjustment, Integer> {

    List<InventoryAdjustment> findBySupplyId(Integer supplyId);

    List<InventoryAdjustment> findByUserId(Integer userId);

    List<InventoryAdjustment> findByAdjustmentType(String adjustmentType);

    List<InventoryAdjustment> findBySupplyIdAndAdjustmentType(Integer supplyId, String adjustmentType);
}
