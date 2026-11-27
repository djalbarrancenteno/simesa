package com.simesa.backend.repository;

import com.simesa.backend.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link Role} (tabla `roles`).
 * Consultas básicas justificadas por el diccionario (§2.1): búsqueda de rol por su nombre técnico.
 */
@Repository
public interface RoleRepository extends JpaRepository<Role, Integer> {

    /** Busca un rol por su nombre técnico único (admin, waiter, kitchen, cashier). */
    Optional<Role> findByName(String name);
}