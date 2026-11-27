package com.simesa.backend.repository;

import com.simesa.backend.model.Sector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link Sector} (tabla {@code sectors}).
 * Consultas mínimas de la Fase 3.1 (CH-M03-01, {@code MODULO3_BACKEND_SPEC.md §2.9}).
 */
@Repository
public interface SectorRepository extends JpaRepository<Sector, Integer> {

    /** Busca un sector por su nombre único (UK {@code uk_sectors_name}). */
    Optional<Sector> findByName(String name);

    /** Verifica la existencia de un sector por nombre (UK {@code uk_sectors_name}). */
    boolean existsByName(String name);

    /** Lista los sectores ordenados por nombre ascendente. */
    List<Sector> findAllByOrderByNameAsc();
}
