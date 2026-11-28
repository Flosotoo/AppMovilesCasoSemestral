package com.teqmed.maestros.repository;

import com.teqmed.maestros.model.ParametroSistema;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ParametroSistemaRepository extends JpaRepository<ParametroSistema, Long> {
    Optional<ParametroSistema> findByTipo(String tipo);
}
