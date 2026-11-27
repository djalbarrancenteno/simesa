package com.simesa.backend.repository;

import com.simesa.backend.model.Recipe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio de la entidad {@link Recipe} (tabla {@code recipes}).
 * M�todos de consulta por producto e insumo relacionados.
 */
@Repository
public interface RecipeRepository extends JpaRepository<Recipe, Integer> {

    List<Recipe> findByProductId(Integer productId);

    List<Recipe> findBySupplyId(Integer supplyId);

    List<Recipe> findByProductIdAndSupplyId(Integer productId, Integer supplyId);
}
