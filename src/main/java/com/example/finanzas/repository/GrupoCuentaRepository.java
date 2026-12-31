package com.example.finanzas.repository;

import com.example.finanzas.model.GrupoCuentaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GrupoCuentaRepository extends JpaRepository<GrupoCuentaEntity, Long> {
    List<GrupoCuentaEntity> findByUserIdOrderById(UUID userId);
}
