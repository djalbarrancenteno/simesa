package com.simesa.backend.service;

import com.simesa.backend.dto.AuthorizationRequest;
import com.simesa.backend.dto.CreateTerminalRequest;
import com.simesa.backend.dto.TerminalResponse;
import com.simesa.backend.dto.UpdateTerminalRequest;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Terminal;
import com.simesa.backend.model.enums.TerminalStatus;
import com.simesa.backend.repository.TerminalRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Registro, autorización y baja de terminales (CH-M01-06, RF-04).
 *
 * <p>Reglas según Diccionario de Datos §2.3:</p>
 * <ul>
 *   <li>{@code code} único: duplicado → 409.</li>
 *   <li>{@code areaType} ∈ {Sala, Cocina, Barra, Caja}: inválido → 400.</li>
 *   <li>Autorización/baja de habilitación vía {@code authorized} booleano.</li>
 *   <li>Baja definitiva con DELETE (los terminales no tienen FK entrantes).</li>
 * </ul>
 *
 * <p>(RF-04, 27-11-2026) Estado de conexión real: todo terminal nace
 * {@code DISCONNECTED}; la única vía a {@code CONNECTED} es el latido autenticado
 * {@link #heartbeat(String)} de un dispositivo real sobre un terminal autorizado.
 * Ninguna otra operación (crear, editar, autorizar) puede conectar un terminal.</p>
 */
@Service
public class TerminalService {

    /** Áreas operativas válidas (Diccionario §2.3 y contrato). */
    public static final Set<String> VALID_AREA_TYPES = Set.of("Sala", "Cocina", "Barra", "Caja");

    private final TerminalRepository terminalRepository;

    public TerminalService(TerminalRepository terminalRepository) {
        this.terminalRepository = terminalRepository;
    }

    /** Listado completa de terminales registrados (CH-M01-06). */
    @Transactional(readOnly = true)
    public List<TerminalResponse> listTerminals() {
        return terminalRepository.findAll().stream().map(TerminalResponse::from).toList();
    }

    /**
     * Registra un terminal nuevo: sin autorización y {@code DISCONNECTED}
     * (RF-04 y §2.3: {@code is_authorized} default FALSE; la conexión solo
     * puede originarla un dispositivo real).
     *
     * @throws ApiException 400 si el área es inválida, 409 si el código duplica
     */
    @Transactional
    public TerminalResponse createTerminal(CreateTerminalRequest request) {
        resolveAreaType(request.areaType());

        if (terminalRepository.findByCode(request.code()).isPresent()) {
            throw ApiException.conflict("El código del terminal ya existe");
        }

        Terminal terminal = new Terminal();
        terminal.setCode(request.code());
        terminal.setName(request.name());
        terminal.setAreaType(request.areaType());
        terminal.setIsAuthorized(false);
        terminal.setConnectionStatus(TerminalStatus.DISCONNECTED);

        try {
            Terminal saved = terminalRepository.saveAndFlush(terminal);
            return TerminalResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("El código del terminal ya existe");
        }
    }

    /**
     * Actualiza nombre y área del terminal (el código no se modifica).
     *
     * @throws ApiException 404 si no existe, 400 si el área es inválida
     */
    @Transactional
    public TerminalResponse updateTerminal(Integer id, UpdateTerminalRequest request) {
        Terminal terminal = findTerminal(id);
        resolveAreaType(request.areaType());

        terminal.setName(request.name());
        terminal.setAreaType(request.areaType());
        return TerminalResponse.from(terminalRepository.save(terminal));
    }

    /**
     * Autoriza o da de baja (habilitación) el terminal para operar transacciones.
     *
     * @throws ApiException 404 si no existe
     */
    @Transactional
    public TerminalResponse authorizeTerminal(Integer id, AuthorizationRequest request) {
        Terminal terminal = findTerminal(id);
        terminal.setIsAuthorized(request.authorized());
        return TerminalResponse.from(terminalRepository.save(terminal));
    }

    /**
     * Baja definitiva del terminal (CH-M01-06).
     *
     * @throws ApiException 404 si no existe
     */
    @Transactional
    public void deleteTerminal(Integer id) {
        Terminal terminal = findTerminal(id);
        terminalRepository.delete(terminal);
    }

    /**
     * Latido real de dispositivo (RF-04): única vía que marca un terminal como
     * {@code CONNECTED}. El llamador está autenticado por el JWT de su operador
     * (filtro de seguridad + {@code @PreAuthorize("isAuthenticated()")}); el terminal
     * debe existir y estar autorizado por el Administrador ({@code isAuthorized = true},
     * RF-04 «registrar, autorizar y dar de baja»).
     * <p>
     * No existe desconexión por timeout ni por logout del operador: ninguna spec
     * lo define y queda documentado en el contrato como decisión explícita.
     *
     * @throws ApiException 404 si el código no existe;
     *                      403 si el terminal no está autorizado
     */
    @Transactional
    public TerminalResponse heartbeat(String code) {
        Terminal terminal = terminalRepository.findByCode(code)
                .orElseThrow(() -> ApiException.notFound("Terminal no encontrado"));
        if (!Boolean.TRUE.equals(terminal.getIsAuthorized())) {
            throw ApiException.forbidden("El terminal no está autorizado");
        }
        terminal.setConnectionStatus(TerminalStatus.CONNECTED);
        return TerminalResponse.from(terminalRepository.save(terminal));
    }

    private Terminal findTerminal(Integer id) {
        return terminalRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Terminal no encontrado"));
    }

    /** Valida el área operativa. */
    private void resolveAreaType(String areaType) {
        if (areaType == null || !VALID_AREA_TYPES.contains(areaType)) {
            throw ApiException.badRequest("Área inválida: debe ser Sala, Cocina, Barra o Caja");
        }
    }
}
