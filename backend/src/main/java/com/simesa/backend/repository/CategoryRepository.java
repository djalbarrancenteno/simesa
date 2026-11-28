package com.simesa.backend.repository;

import com.simesa.backend.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio de la entidad {@link Category} (tabla {@code categories}).
 * M�todos de consulta por estado activo y nombre.
 */
@Repository
public interface CategoryRepository extends JpaRepository<Category, Integer> {

    List<Category> findByIsActiveTrue();

    List<Category> findByNameContainingIgnoreCaseAndIsActiveTrue(String name);

    /** Búsqueda por nombre exacto (clave natural única): sembrado idempotente. */
    Optional<Category> findByName(String name);

    boolean existsByNameAndIsActiveTrue(String name);

    /** Cuenta las categorías cuyo {@code destination_area} coincide con el nombre del área
     * (incluye inactivas; {@code categoriesCount} de {@code GET /api/preparation-areas},
     * {@code MODULO4_BACKEND_SPEC.md §4.2.1}). */
    long countByDestinationArea(String destinationArea);

    /** Verifica si alguna categoría referencia el área por nombre (409 de renombrado/eliminación,
     * {@code MODULO4_BACKEND_SPEC.md §4.2.3 / §4.2.4}); cuenta todas las filas, sin filtro IsActive. */
    boolean existsByDestinationArea(String destinationArea);
}
