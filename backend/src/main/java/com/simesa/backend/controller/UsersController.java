package com.simesa.backend.controller;

import com.simesa.backend.dto.ChangePasswordRequest;
import com.simesa.backend.dto.CreateUserRequest;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.UpdateUserRequest;
import com.simesa.backend.dto.UserResponse;
import com.simesa.backend.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controlador de gestión de cuentas de usuario (CH-M01-05, RF-03): listado,
 * creación, actualización y cambio de contraseña, exclusivos de admin.
 * <p>
 * (Limpieza 27-11-2026) Se eliminaron los métodos muertos
 * {@code createUserForWaiter/Kitchen/Cashier}: handlers sin {@code @PostMapping}
 * (inalcanzables por HTTP) que además contradecían RF-03 (la administración de
 * cuentas es exclusiva del Administrador).
 */
@RestController
@RequestMapping("/api/users")
public class UsersController {

    private final UserService userService;

    public UsersController(UserService userService) {
        this.userService = userService;
    }

    /**
     * LISTAR USUARIOS - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public List<UserResponse> listUsers() {
        return userService.listUsers();
    }

    /**
     * CREAR USUARIO - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public UserResponse createUser(@Valid @RequestBody CreateUserRequest request) {
        return userService.createUser(request);
    }

    /**
     * ACTUALIZAR USUARIO - Solo ROLE_ADMIN (CH-M01-04 RBAC).
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public UserResponse updateUser(@PathVariable Integer id,
                                   @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateUser(id, request);
    }

    /**
     * CAMBIAR CONTRASEÑA - Solo ROLE_ADMIN (CH-M01-05, RF-03).
     * @PreAuthorize("hasAuthority('ROLE_admin')")
     */
    @PostMapping("/{id}/password")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public MessageResponse changePassword(@PathVariable Integer id,
                                          @Valid @RequestBody ChangePasswordRequest request) {
        return userService.changePassword(id, request);
    }
}