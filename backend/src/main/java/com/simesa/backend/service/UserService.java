package com.simesa.backend.service;

import com.simesa.backend.dto.ChangePasswordRequest;
import com.simesa.backend.dto.CreateUserRequest;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.UpdateUserRequest;
import com.simesa.backend.dto.UserResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.RoleRepository;
import com.simesa.backend.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Gestión de cuentas de usuario (CH-M01-05, RF-03).
 *
 * <p>Reglas:</p>
 * <ul>
 *   <li>Roles válidos: admin, waiter, kitchen, cashier (roles RBAC del contrato).</li>
 *   <li>{@code username} único: duplicado → 409 (restricción UNIQUE §2.2).</li>
 *   <li>Baja de usuario = {@code active = false}; <b>nunca</b> borrado físico
 *       por integridad FK {@code ON DELETE RESTRICT} de otras tablas.</li>
 *   <li>Contraseña hasheada con bcrypt antes de persistir (RNF-04).</li>
 * </ul>
 */
@Service
public class UserService {

    /** Roles válidos según el contrato API congelado. */
    public static final Set<String> VALID_ROLES = Set.of("admin", "waiter", "kitchen", "cashier");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Listado completa de usuarios con sus roles (CH-M01-05). */
    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    /**
     * Crea un usuario.
     *
     * @throws ApiException 400 si el rol es inválido o la contraseña está vacía (ya
     *                       validada por Bean Validation), 409 si el username duplica
     */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        Role role = resolveRole(request.role());

        if (userRepository.findByUsername(request.username()).isPresent()) {
            throw ApiException.conflict("El nombre de usuario ya existe");
        }

        User user = new User();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName());
        user.setRole(role);
        user.setIsActive(true);

        try {
            User saved = userRepository.saveAndFlush(user);
            return UserResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            // Carrera entre verificación y escritura: la restricción UNIQUE manda.
            throw ApiException.conflict("El nombre de usuario ya existe");
        }
    }

    /**
     * Actualiza nombre completo, rol y estado activo del usuario.
     * La baja se hace con {@code active = false} (sin borrado físico).
     *
     * @throws ApiException 404 si no existe, 400 si el rol es inválido
     */
    @Transactional
    public UserResponse updateUser(Integer id, UpdateUserRequest request) {
        User user = findUser(id);
        Role role = resolveRole(request.role());

        user.setFullName(request.fullName());
        user.setRole(role);
        user.setIsActive(request.active());
        User saved = userRepository.save(user);
        return UserResponse.from(saved);
    }

    /**
     * Cambia la contraseña del usuario (hash bcrypt).
     *
     * @throws ApiException 404 si no existe
     */
    @Transactional
    public MessageResponse changePassword(Integer id, ChangePasswordRequest request) {
        User user = findUser(id);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        return new MessageResponse("Contraseña actualizada correctamente");
    }

    private User findUser(Integer id) {
        return userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Usuario no encontrado"));
    }

    /**
     * Valida el nombre técnico del rol contra los roles válidos del contrato y lo
     * carga desde la tabla {@code roles}.
     *
     * @throws ApiException 400 si el rol no es válido
     */
    private Role resolveRole(String roleName) {
        if (roleName == null || !VALID_ROLES.contains(roleName)) {
            throw ApiException.badRequest("Rol inválido: debe ser admin, waiter, kitchen o cashier");
        }
        return roleRepository.findByName(roleName)
                .orElseThrow(() -> ApiException.badRequest("Rol inválido: no existe en el sistema"));
    }
}
