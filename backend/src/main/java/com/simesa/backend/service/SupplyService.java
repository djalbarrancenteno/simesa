package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplyRequest;
import com.simesa.backend.dto.SupplyResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Supply;
import com.simesa.backend.repository.SupplyRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gestión de insumos / suministros de almacén (CH-M02-06, RF-25).
 */
@Service
public class SupplyService {

    private final SupplyRepository supplyRepository;

    public SupplyService(SupplyRepository supplyRepository) {
        this.supplyRepository = supplyRepository;
    }

    /**
     * Listar insumos. {@code lowStock=true} filtra {@code stock_current <= min_stock}.
     * Por defecto lista insumos activos (aunque se pueda pasar {@code isActive=false}).
     */
    @Transactional(readOnly = true)
    public List<SupplyResponse> listSupplies(Boolean lowStock, Boolean isActive) {
        List<Supply> supplies = supplyRepository.findAll().stream()
                .filter(s -> isActive == null || s.getIsActive().equals(isActive))
                .toList();
        if (Boolean.TRUE.equals(lowStock)) {
            supplies = supplies.stream()
                    .filter(s -> {
                        BigDecimal stock = s.getStockCurrent() == null ? BigDecimal.ZERO : s.getStockCurrent();
                        BigDecimal min = s.getMinStock() == null ? BigDecimal.ZERO : s.getMinStock();
                        return stock.compareTo(min) <= 0;
                    })
                    .toList();
        }
        return supplies.stream().map(SupplyResponse::from).toList();
    }

    /** Obtener insumo por id (404 si no existe). */
    @Transactional(readOnly = true)
    public SupplyResponse getSupply(Integer id) {
        Supply supply = supplyRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));
        return SupplyResponse.from(supply);
    }

    /** Crear insumo. El código debe ser único. */
    @Transactional
    public SupplyResponse createSupply(SupplyRequest request) {
        if (supplyRepository.findByCode(request.code()) != null) {
            throw ApiException.conflict("Ya existe un insumo con ese código");
        }
        Supply supply = new Supply();
        supply.setCode(request.code());
        supply.setName(request.name());
        supply.setUnitBase(request.unitBase());
        supply.setUnitPurchase(request.unitPurchase());
        supply.setConversionFactor(request.conversionFactor() == null ? BigDecimal.ONE : request.conversionFactor());
        supply.setUnitCost(request.unitCost() == null ? BigDecimal.ZERO : request.unitCost());
        supply.setStockCurrent(request.stockCurrent() == null ? BigDecimal.ZERO : request.stockCurrent());
        supply.setMinStock(request.minStock() == null ? BigDecimal.ZERO : request.minStock());
        supply.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        try {
            Supply saved = supplyRepository.saveAndFlush(supply);
            return SupplyResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe un insumo con ese código");
        }
    }

    /** Actualizar insumo. El código debe ser único entre los demás insumos. */
    @Transactional
    public SupplyResponse updateSupply(Integer id, SupplyRequest request) {
        Supply supply = supplyRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));
        Supply existing = supplyRepository.findByCode(request.code());
        if (existing != null && !existing.getId().equals(id)) {
            throw ApiException.conflict("Ya existe un insumo con ese código");
        }
        supply.setCode(request.code());
        supply.setName(request.name());
        supply.setUnitBase(request.unitBase());
        supply.setUnitPurchase(request.unitPurchase());
        supply.setConversionFactor(request.conversionFactor() == null ? supply.getConversionFactor()
                : request.conversionFactor());
        supply.setUnitCost(request.unitCost() == null ? supply.getUnitCost() : request.unitCost());
        supply.setStockCurrent(request.stockCurrent() == null ? supply.getStockCurrent() : request.stockCurrent());
        supply.setMinStock(request.minStock() == null ? supply.getMinStock() : request.minStock());
        supply.setIsActive(request.isActive() == null ? supply.getIsActive() : request.isActive());
        try {
            Supply saved = supplyRepository.save(supply);
            return SupplyResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe un insumo con ese código");
        }
    }

    /** Desactivar insumo (soft delete). */
    @Transactional
    public MessageResponse deactivateSupply(Integer id) {
        Supply supply = supplyRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Insumo no encontrado"));
        supply.setIsActive(Boolean.FALSE);
        supplyRepository.save(supply);
        return new MessageResponse("Insumo desactivado correctamente");
    }
}
