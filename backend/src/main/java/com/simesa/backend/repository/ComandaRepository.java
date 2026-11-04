package com.simesa.backend.repository;

import com.simesa.backend.model.Comanda;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ComandaRepository extends JpaRepository<Comanda, Integer> {
    Optional<Comanda> findByUuidOffline(UUID uuidOffline);
    List<Comanda> findByEstadoComanda(String estadoComanda);
    List<Comanda> findByMesoneroIdUsuarioAndEstadoComanda(Integer idMesonero, String estadoComanda);
}
