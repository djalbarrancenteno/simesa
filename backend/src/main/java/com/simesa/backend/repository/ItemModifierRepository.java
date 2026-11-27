package com.simesa.backend.repository;

import com.simesa.backend.model.ItemModifier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio JPA para la entidad {@link ItemModifier} (tabla {@code item_modifiers}).
 * Consultas mínimas de la Fase 3.1 (CH-M03-06, {@code MODULO3_BACKEND_SPEC.md §2.9}).
 */
@Repository
public interface ItemModifierRepository extends JpaRepository<ItemModifier, Integer> {

    /** Lista los modificadores de un ítem. */
    List<ItemModifier> findByOrderItemId(Integer orderItemId);

    /** Elimina los modificadores de un ítem (anulación total del ítem). */
    void deleteByOrderItemId(Integer orderItemId);
}
