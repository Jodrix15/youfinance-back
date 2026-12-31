package com.example.finanzas.repository;

import com.example.finanzas.model.InversionPrecioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InversionPrecioRepository extends JpaRepository<InversionPrecioEntity, Long> {
    Optional<InversionPrecioEntity> findByInversionIdAndFecha(Long inversionId, LocalDate fecha);
    List<InversionPrecioEntity> findByInversionIdOrderByFecha(Long inversionId);
    List<InversionPrecioEntity> findByInversionUserIdOrderByFecha(UUID userId);

    @Modifying
    @Query("delete from InversionPrecioEntity p where p.inversion.id = :id")
    void borrarDe(@Param("id") Long inversionId);

    @Modifying
    @Query("delete from InversionPrecioEntity p where p.inversion.id = :id and p.fecha > :fecha")
    void borrarDespuesDe(@Param("id") Long inversionId, @Param("fecha") LocalDate fecha);
}
