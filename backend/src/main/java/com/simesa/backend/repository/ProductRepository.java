package com.simesa.backend.repository;

import com.simesa.backend.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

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
}
