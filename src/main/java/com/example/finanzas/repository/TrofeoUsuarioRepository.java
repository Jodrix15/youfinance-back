package com.example.finanzas.repository;

import com.example.finanzas.model.TrofeoUsuarioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TrofeoUsuarioRepository extends JpaRepository<TrofeoUsuarioEntity, Long> {

    List<TrofeoUsuarioEntity> findByUserId(UUID userId);

    /** Con la app abierta en dos sitios, los dos pueden intentarlo a la vez: el segundo no hace nada. */
    @Modifying
    @Query(value = "insert ignore into trofeo_usuario (user_id, codigo, fecha) values (:userId, :codigo, :fecha)",
            nativeQuery = true)
    void conseguir(@Param("userId") String userId, @Param("codigo") String codigo, @Param("fecha") LocalDate fecha);

    @Modifying
    @Query("update TrofeoUsuarioEntity t set t.visto = true where t.user.id = :userId and t.codigo in :codigos")
    void marcarVistos(@Param("userId") UUID userId, @Param("codigos") Collection<String> codigos);
}
