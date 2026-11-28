package com.simesa.backend.config;

import com.simesa.backend.security.JwtAuthenticationFilter;
import com.simesa.backend.security.JwtService;
import com.simesa.backend.security.RestAccessDeniedHandler;
import com.simesa.backend.security.RestAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Configuración de seguridad del Módulo 1 (CH-M01-04): RBAC con JWT estadoless.
 *
 * <p>Reglas del contrato API congelado:</p>
 * <ul>
 *   <li>{@code POST /api/auth/login} → público.</li>
 *   <li>{@code POST /api/terminals/{code}/heartbeat} → autenticado (RF-04: latido
 *       real del dispositivo; única vía que marca un terminal como conectado).</li>
 *   <li>{@code /api/users/**} y {@code /api/terminals/**} → solo rol {@code admin}.</li>
 *   <li>Resto de {@code /api/**} → autenticado (token Bearer válido).</li>
 * </ul>
 *
 * <p>Los errores 401/403 se responden con cuerpo {@code {"error": "..."}} en español
 * mediante {@link RestAuthenticationEntryPoint} y {@link RestAccessDeniedHandler}.
 * La defensa en profundidad se refuerza con {@code @PreAuthorize} en los controladores
 * (habilitado por {@link EnableMethodSecurity}).</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService) {
        http
                // API estadoless con tokens Bearer: CSRF no aplica.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Contrato: login público (CH-M01-03)
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        // (RF-04) Latido de terminal: el dispositivo autenticado (JWT de su
                        // operador) anuncia su presencia real; es la única vía que conecta un
                        // terminal. La gestión de terminales sigue siendo exclusiva de admin.
                        .requestMatchers(HttpMethod.POST, "/api/terminals/*/heartbeat").authenticated()
                        // Contrato: gestión de usuarios y terminales solo admin (CH-M01-04).
                        // Spring hasAuthority("ROLE_admin") checks for the "ROLE_admin" authority (convención unificada).
                        .requestMatchers("/api/users/**", "/api/terminals/**").hasAuthority("ROLE_admin")
                        // Contrato: el resto de la API requiere autenticación
                        .requestMatchers("/api/**").authenticated()
                        // Fuera de /api solo se sirve el SPA (frontend compilado en
                        // resources/static): index.html, assets y el forward de
                        // SpaForwardController. Se permite el acceso público porque no
                        // expone datos; la API sigue protegida por JWT.
                        .anyRequest().permitAll())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new RestAuthenticationEntryPoint())
                        .accessDeniedHandler(new RestAccessDeniedHandler()))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Hash unidireccional con sal bcrypt para `users.password_hash` (RNF-04).
     * El factor de costo se fija explícitamente en 10, el mínimo exigido por
     * RNF-04 («factor de costo mínimo de 10»); se verifica por reflexión en
     * {@code SecurityConfigTest}.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    /**
     * Orígenes CORS permitidos para la PWA y redes LAN (propiedad {@code cors.allowed-origins},
     * separados por coma). Por defecto acepta la red LAN 192.168.x.x para desarrollo en LAN.
     * También mantiene el origen de desarrollo localhost:5173 como fallback.
     * Se resuelven con {@code allowedOriginPatterns} para que los comodines de red
     * (p. ej. {@code https://192.168.*:*}) funcionen en el perfil prod.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${cors.allowed-origins:https://192.168.*:*,http://192.168.*:*,http://localhost:5173}") String allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        // Aceptar origen único o rango de red 192.168.x.x (patrones de origen: se
        // expanden a cualquier host/puerto de la LAN 192.168.*).
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .toList();
        configuration.setAllowedOriginPatterns(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        // (M6 backlog / Fase 7.1 §5.1) La PWA necesita leer el nombre de archivo de las
        // exportaciones M6 (Content-Disposition) desde JavaScript en el navegador.
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        // Hallazgo M-3 (auditoría de seguridad): allowCredentials(false). La PWA
        // envía el token como cabecera Authorization: Bearer <jwt> de forma
        // manual (no usa cookies ni credenciales implícitas), así que permitir
        // credentials no aporta nada y solo amplía la superficie de ataque CSRF/
        // exfiltración cross-origin. Los orígenes LAN 192.168.x.x se mantienen
        // (requisito del proyecto: acceso desde la red local).
        configuration.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        // El SPA servido por el backend llama a /api desde su propio origen; CORS
        // se mantiene solo en la API y cubre clientes PWA en desarrollo (5173).
        return source;
    }
}
