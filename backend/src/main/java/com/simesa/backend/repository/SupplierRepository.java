package com.simesa.backend.repository;

import com.simesa.backend.model.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio de la entidad {@link Supplier} (tabla {@code suppliers}).
 * M�todos de consulta por tax_id, nombre y estado activo.
 */
@Repository
public interface SupplierRepository extends JpaRepository<Supplier, Integer> {

    Supplier findByTaxId(String taxId);

    List<Supplier> findByIsActiveTrue();

    List<Supplier> findByNameContainingIgnoreCaseAndIsActiveTrue(String name, Boolean isActive);
}
