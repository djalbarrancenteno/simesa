package com.simesa.backend.repository;

import com.simesa.backend.model.Supply;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * Repositorio de la entidad {@link Supply} (tabla {@code supplies}).
 * M�todos de consulta por c�digo, nombre, stock m�nimo y estado activo.
 */
@Repository
public interface SupplyRepository extends JpaRepository<Supply, Integer> {

    Supply findByCode(String code);

    List<Supply> findByIsActiveTrue();

    List<Supply> findByStockCurrentLessThanAndIsActiveTrue(BigDecimal minStock, Boolean isActive);

    List<Supply> findByNameContainingIgnoreCaseAndIsActiveTrue(String name, Boolean isActive);
}
