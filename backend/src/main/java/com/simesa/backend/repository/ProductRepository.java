package com.simesa.backend.repository;

import com.simesa.backend.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio de la entidad {@link Product} (tabla {@code products}).
 * M�todos de consulta por estado activo, categor�a y �rea de destino.
 */
@Repository
public interface ProductRepository extends JpaRepository<Product, Integer> {

    List<Product> findByIsActiveTrue();

    List<Product> findByCategoryIdAndIsActiveTrue(Integer categoryId);

    List<Product> findByIsCompositeAndIsActiveTrue(Boolean isComposite, Boolean isActive);

    List<Product> findByDestinationAreaAndIsActiveTrue(String destinationArea);

    boolean existsByNameAndIsActiveTrue(String name);

    /** Búsqueda por nombre exacto: clave natural de facto del sembrado de demostración. */
    Optional<Product> findByName(String name);

    /** Verifica si algún producto referencia el área por nombre (409 de renombrado/eliminación de
     * áreas de preparación, {@code MODULO4_BACKEND_SPEC.md §4.2.3 / §4.2.4}). */
    boolean existsByDestinationArea(String destinationArea);
}
