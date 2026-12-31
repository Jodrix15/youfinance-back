package com.example.finanzas.repository;

import com.example.finanzas.model.CategoriaGrupoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoriaGrupoRepository extends JpaRepository<CategoriaGrupoEntity, Long> {
    List<CategoriaGrupoEntity> findByUserIdOrderByOrdenAscIdAsc(UUID userId);
    Optional<CategoriaGrupoEntity> findByIdAndUserId(Long id, UUID userId);
}
