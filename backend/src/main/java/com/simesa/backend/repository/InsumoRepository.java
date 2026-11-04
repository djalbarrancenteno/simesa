package com.simesa.backend.repository;

import com.simesa.backend.model.Insumo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InsumoRepository extends JpaRepository<Insumo, Integer> {
    Optional<Insumo> findByCodigo(String codigo);
    List<Insumo> findByActivoTrue();
}
