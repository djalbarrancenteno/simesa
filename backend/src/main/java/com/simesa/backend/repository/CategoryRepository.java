package com.simesa.backend.repository;

import com.simesa.backend.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio de la entidad {@link Category} (tabla {@code categories}).
 * M�todos de consulta por estado activo y nombre.
 */
@Repository
public interface CategoryRepository extends JpaRepository<Category, Integer> {

    List<Category> findByIsActiveTrue();

    List<Category> findByNameContainingIgnoreCaseAndIsActiveTrue(String name);

    boolean existsByNameAndIsActiveTrue(String name);
}
