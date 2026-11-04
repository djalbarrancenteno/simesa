package com.simesa.backend.repository;

import com.simesa.backend.model.PagoFactura;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PagoFacturaRepository extends JpaRepository<PagoFactura, Integer> {
    List<PagoFactura> findByFacturaVentaIdFactura(Integer idFactura);
}
