package com.simesa.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Entidad JPA de la tabla `users` (Diccionario de Datos §2.2).
 * Extiende Auditable para campos UTC consistentes (CH-M01-02).
 */
@Entity
@Table(
    name = "users",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_users_username", columnNames = "username")
    }
)
public class User extends Auditable {

    /** Identificador único autoincremental del usuario (PK). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /** Nombre de usuario único para inicio de sesión (VARCHAR 50, NOT NULL, UNIQUE). */
    @Column(name = "username", nullable = false, length = 50)
    private String username;

    /** Hash criptográfico de la contraseña (bcrypt o Argon2, RNF-04). */
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    /** Nombre y apellido completo del operador (VARCHAR 150, NOT NULL). */
    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    /**
     * Rol asociado (FK `role_id` → `roles.id`, NOT NULL).
     * ON DELETE RESTRICT / ON UPDATE CASCADE (§2.2 y §7.1 del diccionario).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "role_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_users_role_id")
    )
    @OnDelete(action = OnDeleteAction.RESTRICT)
    private Role role;

    /** Estado operativo del usuario (TRUE activo, FALSE suspendido). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public User() {}

    /** Constructor que delega en Auditable para created_at y sync_status. */
    public User(String username, String passwordHash, String fullName, Role role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.isActive = true;
        // createdAt, lastModifiedDate, syncStatus heredados de Auditable
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}