package com.simesa.backend.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba unitaria del {@code PasswordEncoder} declarado en {@code SecurityConfig}
 * (RNF-04: «bcrypt con factor de costo mínimo de 10»).
 * <p>
 * El bean se instancia directamente (método público de la configuración, sin
 * contexto Spring) y el factor de costo se comprueba por reflexión sobre el
 * campo {@code strength} de {@code BCryptPasswordEncoder}.
 */
class SecurityConfigTest {

    @Test
    @DisplayName("RNF-04: el PasswordEncoder es bcrypt con strength >= 10")
    void testPasswordEncoderIsBcryptWithMinimumStrength() throws Exception {
        PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

        BCryptPasswordEncoder bcrypt = assertInstanceOf(BCryptPasswordEncoder.class, encoder,
                "El PasswordEncoder debe ser BCryptPasswordEncoder (RNF-04)");
        Field strength = BCryptPasswordEncoder.class.getDeclaredField("strength");
        strength.setAccessible(true);
        int cost = strength.getInt(bcrypt);

        assertTrue(cost >= 10,
                "El factor de costo bcrypt debe ser >= 10 (RNF-04); es " + cost);
        assertEquals(10, cost);
    }

    @Test
    @DisplayName("RNF-04: el hash producido es bcrypt verificable (prefijo $2a$10$)")
    void testPasswordEncoderProducesBcryptHash() {
        PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

        String hash = encoder.encode("admin123");

        assertTrue(hash.startsWith("$2a$10$"), "El hash debe ser bcrypt con costo 10: " + hash);
        assertTrue(encoder.matches("admin123", hash));
        assertTrue(hash.length() >= 59);
    }
}