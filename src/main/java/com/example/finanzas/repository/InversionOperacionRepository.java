package com.example.finanzas.repository;

import com.example.finanzas.model.InversionOperacionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InversionOperacionRepository extends JpaRepository<InversionOperacionEntity, Long> {
    Optional<InversionOperacionEntity> findByTransaccionId(Long transaccionId);
}
