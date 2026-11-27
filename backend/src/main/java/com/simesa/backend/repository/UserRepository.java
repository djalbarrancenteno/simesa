package com.simesa.backend.repository;

import com.simesa.backend.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio JPA para la entidad {@link User} (tabla `users`).
 * Consultas básicas justificadas por el diccionario (§2.2): autenticación por
 * nombre de usuario único y filtro de usuarios operativos (is_active = TRUE).
 */
@Repository
public interface UserRepository extends JpaRepository<User, Integer> {

    /** Busca un usuario por su nombre de login único (`username`). */
    Optional<User> findByUsername(String username);

    /** Busca un usuario activo (is_active = TRUE) por su nombre de login, para inicio de sesión. */
    @Query("select u from User u where u.username = :username and u.isActive = true")
    Optional<User> findActiveByUsername(@Param("username") String username);

    /**
     * Obtiene el usuario con bloqueo pesimista de escritura (M5, RN-08 /
     * {@code MODULO5_BACKEND_SPEC.md §2.2}): la apertura de turno de caja bloquea la fila
     * de {@code users} en la misma transacción que {@code existsByUserIdAndStatus} para
     * cerrar la carrera de dos aperturas simultáneas del mismo cajero (patrón RN-06 de M3).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Integer id);
}