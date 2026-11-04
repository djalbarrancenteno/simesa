package com.simesa.backend.repository;

import com.simesa.backend.model.Mesa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MesaRepository extends JpaRepository<Mesa, Integer> {
    Optional<Mesa> findByNumeroIdentificador(String numeroIdentificador);
    List<Mesa> findByActivaTrue();
    List<Mesa> findByEstadoUsoAndActivaTrue(String estadoUso);
}
