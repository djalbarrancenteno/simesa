package com.simesa.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Servicio de emisión y validación de tokens JWT (CH-M01-03, RF-01, RNF-04, RNF-05).
 *
 * <p>El token se firma con HMAC-SHA256 usando el secreto configurado en la propiedad
 * {@code jwt.secret} (NO se define como literal en el código; se inyecta desde
 * {@code application.properties} o desde la variable de entorno {@code JWT_SECRET}).
 * La expiración es de 12 horas por defecto (propiedad {@code jwt.expiration-ms} = 43200000).</p>
 *
 * <p>Claims emitidos: {@code sub} = username, {@code role} = rol del usuario
 * (admin, waiter, kitchen, cashier), {@code iat} y {@code exp}.</p>
 */
@Service
public class JwtService {

    /** Expiración por defecto: 12 horas en milisegundos (CH-M01-03). */
    public static final long DEFAULT_EXPIRATION_MS = 12L * 60 * 60 * 1000;

    /** Longitud mínima del secreto HMAC-SHA256 en bytes (32 bytes = 256 bits). */
    private static final int MIN_SECRET_BYTES = 32;

    private final javax.crypto.SecretKey secretKey;
    private final long expirationMs;

    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.expiration-ms:" + DEFAULT_EXPIRATION_MS + "}") long expirationMs) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "La propiedad jwt.secret debe tener al menos 32 bytes para firmar tokens HS256.");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    /**
     * Emite un token JWT firmado con expiración de 12 horas.
     *
     * @param username nombre de usuario (claim {@code sub})
     * @param role     nombre técnico del rol (claim {@code role})
     * @return token firmado y fecha de expiración
     */
    public IssuedToken issue(String username, String role) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMs);
        String token = Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(secretKey)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Valida la firma y la expiración del token.
     *
     * @throws JwtException si el token es inválido, manipulado o expirado
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Token emitido junto con su instante de expiración. */
    public record IssuedToken(String token, Instant expiresAt) {
    }
}
