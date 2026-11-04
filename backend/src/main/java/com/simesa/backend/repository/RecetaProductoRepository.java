package com.simesa.backend.repository;

import com.simesa.backend.model.RecetaProducto;
import com.simesa.backend.model.keys.RecetaProductoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecetaProductoRepository extends JpaRepository<RecetaProducto, RecetaProductoId> {
    List<RecetaProducto> findByIdIdProducto(Integer idProducto);
}
