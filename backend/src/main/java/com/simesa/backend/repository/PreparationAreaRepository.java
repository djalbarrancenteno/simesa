package com.simesa.backend.repository;

import com.simesa.backend.model.PreparationArea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link PreparationArea} (tabla {@code preparation_areas}).
 * Consultas mínimas de la Fase 4.1 (CH-M04-01, {@code MODULO4_BACKEND_SPEC.md §2.8 / §4.2}).
 * La unicidad de {@code name} se comprueba contra todas las filas, incluidas las inactivas (§4.2.2).
 */
@Repository
public interface PreparationAreaRepository extends JpaRepository<PreparationArea, Integer> {

    /** Busca un área por su nombre único, activa o inactiva
     * (duplicado en renombrado y existencia exacta del filtro KDS, §4.2.3 / §4.3.1). */
    Optional<PreparationArea> findByName(String name);

    /** Verifica si existe un área con ese nombre, incluidas las inactivas (409 de duplicado, §4.2.2). */
    boolean existsByName(String name);

    /** Lista todas las áreas ordenadas por nombre ascendente (GET /api/preparation-areas, §4.2.1). */
    List<PreparationArea> findAllByOrderByNameAsc();
}
