package com.example.finanzas.repository;

import com.example.finanzas.model.InversionValorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InversionValorRepository extends JpaRepository<InversionValorEntity, Long> {
    List<InversionValorEntity> findByUserIdOrderByFecha(UUID userId);
}
