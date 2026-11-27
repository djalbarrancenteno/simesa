package com.simesa.backend.security;

import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.User;
import com.simesa.backend.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Utilidades de seguridad para la resolución del usuario autenticado a partir del contexto
 * del {@code SecurityContext} (JWT) y de la base de datos (RBAC de M3).
 * <p>
 * El {@code JwtAuthenticationFilter} deja el {@code username} en el {@code SecurityContext};
 * aquí se resuelve el {@code userId} y el nombre técnico del rol. Si el usuario no existe se
 * responde 404 {@code "Usuario autenticado no encontrado"}.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /** Obtiene el userId del usuario autenticado (404 si no existe). */
    public static Integer getCurrentUserId(UserRepository userRepository) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String username = authentication != null ? authentication.getName() : null;
        if (username == null) {
            throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sesión inválida");
        }
        return userRepository.findByUsername(username)
                .map(User::getId)
                .orElseThrow(() -> ApiException.notFound("Usuario autenticado no encontrado"));
    }

    /** Obtiene el nombre técnico del rol (sin prefijo {@code ROLE_}) del usuario autenticado. */
    public static String getCurrentUserRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sesión inválida");
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String value = authority.getAuthority();
            if (value != null && value.startsWith("ROLE_")) {
                return value.substring("ROLE_".length());
            }
            return value;
        }
        throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Sesión inválida");
    }
}
