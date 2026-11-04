package com.simesa.backend.repository;

import com.simesa.backend.model.Terminal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TerminalRepository extends JpaRepository<Terminal, Integer> {
    List<Terminal> findByActivoTrue();
}
