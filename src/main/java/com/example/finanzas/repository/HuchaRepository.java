package com.example.finanzas.repository;

import com.example.finanzas.model.HuchaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface HuchaRepository extends JpaRepository<HuchaEntity, Long> {

    @Query("select h from HuchaEntity h join fetch h.cuenta where h.user.id = :userId order by h.orden, h.id")
    List<HuchaEntity> delUsuario(@Param("userId") UUID userId);

    List<HuchaEntity> findByCuentaId(Long cuentaId);
}
