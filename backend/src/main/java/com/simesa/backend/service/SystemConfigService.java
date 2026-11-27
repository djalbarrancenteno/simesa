package com.simesa.backend.service;

import com.simesa.backend.dto.SystemConfigRequest;
import com.simesa.backend.dto.SystemConfigResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.repository.SystemConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configuración del sistema: fila única de parámetros globales (RF-30, RF-31,
 * {@code MODULO5_BACKEND_SPEC.md §4.7}).
 * <p>
 * Lectura para todo rol autenticado (tasa y al�cuotas para mostrar montos) y
 * actualización exclusiva del Administrador SIEMPRE sobre la fila {@code id = 1}
 * (creada por el seeder §8.1; no se crea ni se borra, 404 si falta). Los cambios
 * aplican de forma inmediata en los cobros subsiguientes: los cobros posteriores
 * leen la tasa/al�cuotas vigentes; las facturas emitidas no se recalculan (RN-07).
 */
@Service
public class SystemConfigService {

    private final SystemConfigRepository systemConfigRepository;

    public SystemConfigService(SystemConfigRepository systemConfigRepository) {
        this.systemConfigRepository = systemConfigRepository;
    }

    /** Lee la fila única {@code id = 1} (404 si el seeder no corrió). */
    @Transactional(readOnly = true)
    public SystemConfigResponse getSystemConfig() {
        return SystemConfigResponse.from(requireConfig());
    }

    /** Actualiza SIEMPRE la fila única {@code id = 1} (no crea ni borra; 404 si falta). */
    @Transactional
    public SystemConfigResponse updateSystemConfig(SystemConfigRequest request) {
        SystemConfig config = requireConfig();
        config.setCompanyName(request.companyName());
        config.setCompanyTaxId(request.companyTaxId());
        config.setAddress(request.address());
        config.setPhone(request.phone());
        config.setLogoPath(request.logoPath());
        config.setExchangeRate(request.exchangeRate());
        config.setIvaPercentage(request.ivaPercentage());
        config.setIgtfPercentage(request.igtfPercentage());
        config.setSyncStatus("SYNCED");
        return SystemConfigResponse.from(systemConfigRepository.save(config));
    }

    private SystemConfig requireConfig() {
        return systemConfigRepository.findById(1)
                .orElseThrow(() -> ApiException.notFound("Configuración del sistema no encontrada"));
    }
}
