package com.example.finanzas.repository;

import com.example.finanzas.model.DeudaCambioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DeudaCambioRepository extends JpaRepository<DeudaCambioEntity, Long> {

    @Query("select c from DeudaCambioEntity c left join fetch c.transaccion where c.deuda.user.id = :userId")
    List<DeudaCambioEntity> findByUserId(@Param("userId") UUID userId);

    @Query("select c from DeudaCambioEntity c left join fetch c.transaccion where c.deuda.id = :deudaId")
    List<DeudaCambioEntity> findByDeudaId(@Param("deudaId") Long deudaId);
}
