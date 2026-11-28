package com.simesa.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;

/**
 * Fallback del SPA (PWA React compilada en {@code resources/static}) para el
 * despliegue LAN en un solo servidor: cualquier GET fuera de {@code /api/**}
 * que no corresponda a un recurso estático (los recursos estáticos se resuelven
 * antes que los controladores) se reenvía a {@code /index.html}.
 * <p>
 * Reglas de captura (según el contrato del despliegue):
 * <ul>
 *   <li>No empieza por {@code /api/}: los endpoints de la API tienen mappings
 *       propios más específicos; una ruta {@code /api/...} sin controlador
 *       responde 404 y nunca devuelve el HTML del SPA.</li>
 *   <li>Último segmento sin punto: los archivos con extensión
 *       ({@code /assets/*.js}, {@code /sw.js}, {@code /favicon.svg}, ...) los
 *       sirve el handler de recursos estáticos de Spring Boot.</li>
 * </ul>
 * El router del frontend usa fragmentos ({@code #/...}), por lo que en la
 * práctica solo se pide {@code /}; los reenvíos de 1 y 2 segmentos cubren
 * además navegaciones directas sin extensión (p. ej. {@code /login}).
 */
@Controller
public class SpaForwardController {

    /** Raíz del SPA: sirve la aplicación compilada. */
    @GetMapping("/")
    public String index() {
        return "forward:/index.html";
    }

    /** Ruta de un segmento sin extensión: forward al index del SPA. */
    @GetMapping("/{path:[^.]*}")
    public String forwardSingleSegment(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return forwardUnlessApi(request, response);
    }

    /** Ruta de dos segmentos sin extensión en ninguno: forward al index del SPA. */
    @GetMapping("/{path1:[^.]*}/{path2:[^.]*}")
    public String forwardTwoSegments(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return forwardUnlessApi(request, response);
    }

    /**
     * Reenvía a {@code /index.html} salvo que la petición pertenezca a la API,
     * en cuyo caso responde 404 (la API nunca debe devolver HTML).
     */
    private String forwardUnlessApi(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        String uri = request.getRequestURI();
        if (uri.equals("/api") || uri.startsWith("/api/")) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return null;
        }
        return "forward:/index.html";
    }
}
