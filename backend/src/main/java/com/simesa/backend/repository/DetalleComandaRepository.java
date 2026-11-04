package com.simesa.backend.repository;

import com.simesa.backend.model.DetalleComanda;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DetalleComandaRepository extends JpaRepository<DetalleComanda, Integer> {
    List<DetalleComanda> findByComandaIdComanda(Integer idComanda);
    List<DetalleComanda> findByEstadoPreparacion(String estadoPreparacion);
}
