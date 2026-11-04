package com.simesa.backend.repository;

import com.simesa.backend.model.FacturaVenta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FacturaVentaRepository extends JpaRepository<FacturaVenta, Integer> {
    Optional<FacturaVenta> findByNumeroControl(String numeroControl);
    Optional<FacturaVenta> findByComandaIdComanda(Integer idComanda);
}
