package com.example.finanzas.repository;

import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.Gastos.GastoRecurrenteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GastoRecurrenteRepository extends JpaRepository<GastoRecurrenteEntity, Long> {
    List<GastoRecurrenteEntity> findByUserId(UUID userId);
    boolean existsByCategoriaId(Long categoriaId);

    @Query("select g.categoria.id, count(g) from GastoRecurrenteEntity g " +
            "where g.user.id = :userId group by g.categoria.id")
    List<Object[]> contarPorCategoria(@Param("userId") UUID userId);

    @Modifying
    @Query("update GastoRecurrenteEntity g set g.categoria = :destino where g.categoria = :origen")
    void pasarACategoria(@Param("origen") CategoriaEntity origen, @Param("destino") CategoriaEntity destino);
}