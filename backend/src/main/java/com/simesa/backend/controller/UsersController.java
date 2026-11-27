package com.simesa.backend.controller;

import com.simesa.backend.dto.CreateUserRequest;
import com.simesa.backend.dto.UpdateUserRequest;
import com.simesa.backend.dto.UserResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
     * CREAR USUARIO PARA MESERO - Solo ROLE_WAITER (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_waiter')")
    public UserResponse createUserForWaiter(@Valid @RequestBody CreateUserRequest request) {
        return userService.createUser(request);
    }

    /**
     * CREAR USUARIO PARA COCINA - Solo ROLE_KITCHEN (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_kitchen')")
    public UserResponse createUserForKitchen(@Valid @RequestBody CreateUserRequest request) {
        return userService.createUser(request);
    }

    /**
     * CREAR USUARIO PARA CAJERO - Solo ROLE_CASHIER (CH-M01-04 RBAC).
     */
    @PreAuthorize("hasAuthority('ROLE_cashier')")
    public UserResponse createUserForCashier(@Valid @RequestBody CreateUserRequest request) {
        return userService.createUser(request);
    }
}