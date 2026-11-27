package com.simesa.backend.service;

import com.simesa.backend.dto.MessageResponse;
import com.simesa.backend.dto.SupplierRequest;
import com.simesa.backend.dto.SupplierResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.repository.SupplierRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gestión de proveedores comerciales (CH-M02-07, Should Have, RF-26).
 */
@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;

    public SupplierService(SupplierRepository supplierRepository) {
        this.supplierRepository = supplierRepository;
    }

    /** Listar proveedores. Por defecto activos (aunque se pueda pasar {@code isActive=false}). */
    @Transactional(readOnly = true)
    public List<SupplierResponse> listSuppliers(Boolean isActive) {
        return supplierRepository.findAll().stream()
                .filter(s -> isActive == null || s.getIsActive().equals(isActive))
                .map(SupplierResponse::from)
                .toList();
    }

    /** Obtener proveedor por id (404 si no existe). */
    @Transactional(readOnly = true)
    public SupplierResponse getSupplier(Integer id) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Proveedor no encontrado"));
        return SupplierResponse.from(supplier);
    }

    /** Crear proveedor. El tax_id debe ser único. */
    @Transactional
    public SupplierResponse createSupplier(SupplierRequest request) {
        if (supplierRepository.findByTaxId(request.taxId()) != null) {
            throw ApiException.conflict("Ya existe un proveedor con ese RIF/fiscal");
        }
        Supplier supplier = new Supplier();
        supplier.setTaxId(request.taxId());
        supplier.setName(request.name());
        supplier.setPhone(request.phone());
        supplier.setEmail(request.email());
        supplier.setAddress(request.address());
        supplier.setIsActive(request.isActive() == null ? Boolean.TRUE : request.isActive());
        try {
            Supplier saved = supplierRepository.saveAndFlush(supplier);
            return SupplierResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe un proveedor con ese RIF/fiscal");
        }
    }

    /** Actualizar proveedor. El tax_id debe ser único entre los demás proveedores. */
    @Transactional
    public SupplierResponse updateSupplier(Integer id, SupplierRequest request) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Proveedor no encontrado"));
        Supplier existing = supplierRepository.findByTaxId(request.taxId());
        if (existing != null && !existing.getId().equals(id)) {
            throw ApiException.conflict("Ya existe un proveedor con ese RIF/fiscal");
        }
        supplier.setTaxId(request.taxId());
        supplier.setName(request.name());
        supplier.setPhone(request.phone());
        supplier.setEmail(request.email());
        supplier.setAddress(request.address());
        supplier.setIsActive(request.isActive() == null ? supplier.getIsActive() : request.isActive());
        try {
            Supplier saved = supplierRepository.save(supplier);
            return SupplierResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Ya existe un proveedor con ese RIF/fiscal");
        }
    }

    /** Desactivar proveedor (soft delete). */
    @Transactional
    public MessageResponse deactivateSupplier(Integer id) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Proveedor no encontrado"));
        supplier.setIsActive(Boolean.FALSE);
        supplierRepository.save(supplier);
        return new MessageResponse("Proveedor desactivado correctamente");
    }
}
