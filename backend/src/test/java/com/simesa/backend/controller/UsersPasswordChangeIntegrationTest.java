package com.simesa.backend.controller;

import com.simesa.backend.dto.ChangePasswordRequest;
import com.simesa.backend.dto.CreateUserRequest;
import com.simesa.backend.dto.LoginRequest;
import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.UserResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.repository.UserRepository;
import com.simesa.backend.security.JwtAuthenticationFilter;
import com.simesa.backend.security.JwtService;
import com.simesa.backend.service.AuthService;
import com.simesa.backend.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba de integración del endpoint {@code POST /api/users/{id}/password}
 * (CH-M01-05, RF-03), con el patrón de {@code BackendApplicationTests} /
 * {@code DevDataSeederTest}: contexto Spring completo sobre una base H2 en
 * memoria aislada con la semilla {@code data-test.sql} (roles del sistema),
 * sin servidor web ni MockMvc (este repositorio no usa esa infraestructura).
 * <p>
 * La cadena real se ejercita sin HTTP: login real ({@code AuthService} +
 * bcrypt + token HS256) → {@code JwtAuthenticationFilter} de producción con
 * la cabecera {@code Authorization: Bearer} → SecurityContext → invocación
 * del bean controlador <b>proxied</b> por {@code @EnableMethodSecurity}. En
 * HTTP esas mismas guardas producen: 200 con {@code {"message": ...}}, 403
 * vía {@code RestAccessDeniedHandler} cuando el rol del token no es admin,
 * 404 {@code "Usuario no encontrado"} y 400 vía {@code @Valid} +
 * {@code GlobalExceptionHandler}.
 * <p>
 * Los datos se preparan con el servicio real, sin colisión con la semilla:
 * base en memoria exclusiva de esta clase + rollback transaccional por prueba.
 */
@SpringBootTest(classes = com.simesa.backend.BackendApplication.class, properties = {
        // Base H2 en memoria aislada para esta prueba (patrón DevDataSeederTest).
        "spring.datasource.url=jdbc:h2:mem:pwdchangeit;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        // Semilla SQL compatible H2: roles del sistema (patrón BackendApplicationTests).
        "spring.sql.init.data-locations=optional:classpath:data-test.sql",
        // Sin respaldos programados dentro de la prueba.
        "backup.enabled=false"
})
@Transactional
class UsersPasswordChangeIntegrationTest {

    private static final String OLD_PASSWORD = "ViejaClave01";
    private static final String NEW_PASSWORD = "NuevaClave02";

    @Autowired
    private UsersController usersController;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    /** El mismo validador que activa {@code @Valid} en la capa HTTP. */
    @Autowired
    private Validator validator;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Autentica un usuario real (login + filtro JWT de producción) y fija el
     * SecurityContext exactamente como lo haría una petición HTTP con token.
     *
     * @return el token JWT emitido (para verificar el contrato stateless)
     */
    private String authenticate(String username, String password) {
        String token = authService.login(new LoginRequest(username, password)).token();
        assertNotNull(token, "El login debe emitir un token JWT");

        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/users/1/password");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        try {
            // Instanciado igual que en SecurityConfig (no es un bean del contexto).
            new JwtAuthenticationFilter(jwtService).doFilter(request, response, (req, res) -> { });
        } catch (IOException | ServletException e) {
            throw new IllegalStateException("El filtro JWT de producción no debería fallar con un token válido", e);
        }
        assertNotNull(SecurityContextHolder.getContext().getAuthentication(),
                "El filtro debe fijar la autenticación del token en el SecurityContext");
        return token;
    }

    /** Crea un usuario real (bcrypt persistido) para usarlo como emisor u objetivo. */
    private UserResponse createUser(String username, String role) {
        return userService.createUser(new CreateUserRequest(
                username, OLD_PASSWORD, "Usuario de prueba " + role, role));
    }

    @Test
    @DisplayName("RF-03: admin cambia contraseña → mensaje exacto, la nueva login funciona y la anterior responde 401")
    void testAdminChangesPasswordThenLoginFlows() {
        UserResponse admin = createUser("pwadmin01", "admin");
        authenticate(admin.username(), OLD_PASSWORD);

        UserResponse target = createUser("pwobjetivo01", "waiter");

        MessageResponse message = usersController.changePassword(
                target.id(), new ChangePasswordRequest(NEW_PASSWORD));

        assertEquals("Contraseña actualizada correctamente", message.message());

        // RNF-04: el hash se regeneró con bcrypt; la clave anterior ya no verifica.
        String hash = userRepository.findByUsername(target.username()).orElseThrow().getPasswordHash();
        assertTrue(passwordEncoder.matches(NEW_PASSWORD, hash),
                "El hash debe verificar la nueva contraseña");
        assertTrue(!passwordEncoder.matches(OLD_PASSWORD, hash),
                "El hash NO debe verificar la contraseña anterior");

        // Login posterior: la nueva contraseña emite token; la anterior responde 401.
        assertNotNull(authService.login(new LoginRequest(target.username(), NEW_PASSWORD)).token());
        ApiException oldPasswordRejected = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest(target.username(), OLD_PASSWORD)));
        assertEquals(401, oldPasswordRejected.getStatus().value());
        assertEquals("Credenciales inválidas", oldPasswordRejected.getMessage());
    }

    @Test
    @DisplayName("RF-03: los JWT activos NO se invalidan al cambiar la contraseña (stateless 12 h)")
    void testTokensRemainValidAfterPasswordChange() {
        UserResponse admin = createUser("pwadmin02", "admin");
        UserResponse target = createUser("pwobjetivo02", "cashier");
        String adminToken = authenticate(admin.username(), OLD_PASSWORD);

        usersController.changePassword(target.id(), new ChangePasswordRequest(NEW_PASSWORD));

        // El token admin emitido antes del cambio sigue firmado y vigente (sin
        // lógica de invalidación: stateless 12 h, CH-M01-03).
        assertDoesNotThrow(() -> jwtService.parse(adminToken),
                "El token activo no debe invalidarse tras un cambio de contraseña");
        // Y sigue autorizando: el SecurityContext derivado del token viejo sigue
        // pasando la guardia de otro endpoint admin.
        assertTrue(usersController.listUsers().stream()
                        .anyMatch(u -> u.username().equals(admin.username())),
                "El token admin emitido antes del cambio sigue autorizando lecturas admin");
    }

    @Test
    @DisplayName("RF-03: token de rol no admin (waiter) responde 403 y no modifica la contraseña")
    void testNonAdminTokenIsForbidden() {
        UserResponse admin = createUser("pwadmin03", "admin");
        UserResponse waiter = createUser("pwmesonero03", "waiter");

        authenticate(waiter.username(), OLD_PASSWORD);

        // Defensa en profundidad real: el bean controlador es un proxy de
        // @EnableMethodSecurity, por lo que la guardia se evalúa en runtime.
        assertTrue(AopUtils.isAopProxy(usersController),
                "El controlador debe estar proxied por la seguridad de métodos");

        assertThrows(AccessDeniedException.class,
                () -> usersController.changePassword(admin.id(), new ChangePasswordRequest(NEW_PASSWORD)),
                "Un token waiter debe recibir 403 (RestAccessDeniedHandler) al cambiar contraseñas");

        // El intento denegado no llegó al servicio: la clave del objetivo no cambió.
        String hash = userRepository.findByUsername(admin.username()).orElseThrow().getPasswordHash();
        assertTrue(passwordEncoder.matches(OLD_PASSWORD, hash),
                "La guardia 403 debe impedir cualquier rehash de la contraseña");
    }

    @Test
    @DisplayName("RF-03: id de usuario inexistente responde 404 \"Usuario no encontrado\"")
    void testUnknownUserYieldsNotFound() {
        UserResponse admin = createUser("pwadmin04", "admin");
        authenticate(admin.username(), OLD_PASSWORD);

        ApiException error = assertThrows(ApiException.class,
                () -> usersController.changePassword(999999, new ChangePasswordRequest(NEW_PASSWORD)));

        assertEquals(404, error.getStatus().value());
        assertEquals("Usuario no encontrado", error.getMessage());
    }

    @Test
    @DisplayName("RF-03: body con newPassword vacío o ausente responde 400 (validación @Valid)")
    void testBlankNewPasswordFailsValidation() {
        // La misma validación que @Valid ejecuta en la capa HTTP: una violación
        // se convierte en 400 {"error": "La nueva contraseña es obligatoria"}
        // vía GlobalExceptionHandler.handleValidation.
        Set<ConstraintViolation<ChangePasswordRequest>> blank =
                validator.validate(new ChangePasswordRequest(""));
        assertEquals(1, blank.size(), "newPassword=\"\" debe violar @NotBlank");
        assertEquals("La nueva contraseña es obligatoria", blank.iterator().next().getMessage());

        Set<ConstraintViolation<ChangePasswordRequest>> missing =
                validator.validate(new ChangePasswordRequest(null));
        assertEquals(1, missing.size(), "newPassword ausente (null) debe violar @NotBlank");
        assertEquals("La nueva contraseña es obligatoria", missing.iterator().next().getMessage());
    }
}
