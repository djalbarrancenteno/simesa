package com.simesa.backend.repository;

import com.simesa.backend.model.FacturaCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FacturaCompraRepository extends JpaRepository<FacturaCompra, Integer> {
    List<FacturaCompra> findByProveedorIdProveedor(Integer idProveedor);
}
