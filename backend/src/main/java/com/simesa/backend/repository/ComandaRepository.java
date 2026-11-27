package com.simesa.backend.repository;

import com.simesa.backend.model.Comanda;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ComandaRepository extends JpaRepository<Comanda, Integer> {
    Optional<Comanda> findByUuidOffline(UUID uuidOffline);
    List<Comanda> findByEstadoComanda(String estadoComanda);

    /**
     * Consulta las comandas de un mesonero (users.id) en un estado dado.
     * Se declara con @Query explícito porque la ruta de propiedad derivada
     * "mesonero.idUsuario" no existe en la entidad User (su PK se llama "id");
     * con JPQL el método conserva su firma original y resuelve correctamente.
     * Uso del Módulo 1: conteo de comandas abiertas de la sesión (RF-05).
     */
    @Query("select c from Comanda c where c.mesonero.id = :idMesonero and c.estadoComanda = :estadoComanda")
    List<Comanda> findByMesoneroIdUsuarioAndEstadoComanda(@Param("idMesonero") Integer idMesonero,
                                                           @Param("estadoComanda") String estadoComanda);

    @Query("select c from Comanda c where c.mesonero.id = :idMesonero and c.syncStatus = :syncStatus")
    List<Comanda> findByMesoneroIdUsuarioAndSyncStatus(@Param("idMesonero") Integer idMesonero,
                                                        @Param("syncStatus") String syncStatus);

    @Query("select c from Comanda c where c.mesonero.id = :idMesonero and c.estadoComanda in :estados")
    List<Comanda> findByMesoneroIdUsuarioAndEstadoComandaIn(@Param("idMesonero") Integer idMesonero,
                                                             @Param("estados") List<String> estados);

    @Query("select count(c) from Comanda c where c.mesonero.id = :idMesonero and c.estadoComanda in :estados")
    Long countByMesoneroIdUsuarioAndEstadoComandaIn(@Param("idMesonero") Integer idMesonero,
                                                     @Param("estados") List<String> estados);
}