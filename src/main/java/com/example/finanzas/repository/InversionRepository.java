package com.example.finanzas.repository;

import com.example.finanzas.model.InversionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface InversionRepository extends JpaRepository<InversionEntity, Long> {
    List<InversionEntity> findByUserId(UUID userId);
    boolean existsByCategoriaId(Long categoriaId);
    List<InversionEntity> findByCategoriaId(Long categoriaId);

    @Query("select i.categoria.id, count(i) from InversionEntity i " +
            "where i.user.id = :userId group by i.categoria.id")
    List<Object[]> contarPorCategoria(@Param("userId") UUID userId);

    boolean existsByCuentaId(Long cuentaId);
    List<InversionEntity> findByCuentaId(Long cuentaId);
}