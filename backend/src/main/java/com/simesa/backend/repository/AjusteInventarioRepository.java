package com.simesa.backend.repository;

import com.simesa.backend.model.AjusteInventario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AjusteInventarioRepository extends JpaRepository<AjusteInventario, Integer> {
    List<AjusteInventario> findByInsumoIdInsumoOrderByFechaHoraDesc(Integer idInsumo);
}
