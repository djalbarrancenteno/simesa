package com.simesa.backend.repository;

import com.simesa.backend.model.Terminal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link Terminal} (tabla `terminals`).
 * Consultas básicas justificadas por el diccionario (§2.3): búsqueda por código
 * único de dispositivo y listado de terminales autorizados (is_authorized = TRUE).
 */
@Repository
public interface TerminalRepository extends JpaRepository<Terminal, Integer> {

    /** Busca un terminal por su código o serial único (`code`). */
    Optional<Terminal> findByCode(String code);

    /** Lista los terminales autorizados para operar transacciones (is_authorized = TRUE). */
    @Query("select t from Terminal t where t.isAuthorized = true")
    List<Terminal> findAuthorized();
}