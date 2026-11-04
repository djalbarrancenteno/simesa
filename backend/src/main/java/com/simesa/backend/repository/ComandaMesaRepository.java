package com.simesa.backend.repository;

import com.simesa.backend.model.ComandaMesa;
import com.simesa.backend.model.keys.ComandaMesaId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ComandaMesaRepository extends JpaRepository<ComandaMesa, ComandaMesaId> {
    List<ComandaMesa> findByIdIdComanda(Integer idComanda);
    List<ComandaMesa> findByIdIdMesa(Integer idMesa);
}
