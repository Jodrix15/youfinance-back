package com.example.finanzas.repository;

import com.example.finanzas.model.InversionFlujoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InversionFlujoRepository extends JpaRepository<InversionFlujoEntity, Long> {
    Optional<InversionFlujoEntity> findByOperacionId(Long operacionId);

    @Query("select f from InversionFlujoEntity f left join fetch f.operacion where f.user.id = :userId order by f.fecha")
    List<InversionFlujoEntity> deUsuario(@Param("userId") UUID userId);
}
