package com.simesa.backend.repository;

import com.simesa.backend.model.SystemConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA de la entidad {@link SystemConfig} (tabla {@code system_config}).
 * <p>
 * Fila �nica de par�metros globales ({@code id = 1}, creada por el seeder,
 * {@code MODULO5_BACKEND_SPEC.md �2.7 / �8.1}). No se definen m�todos adicionales:
 * {@code findById(1)} heredado de {@link JpaRepository} es la �nica v�a de lectura
 * y actualizaci�n (RF-30/RF-31; los cobros posteriores leen la tasa/al�cuotas vigentes,
 * las facturas emitidas no se recalculan).
 */
@Repository
public interface SystemConfigRepository extends JpaRepository<SystemConfig, Integer> {
}
