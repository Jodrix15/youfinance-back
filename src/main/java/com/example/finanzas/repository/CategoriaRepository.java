package com.example.finanzas.repository;

import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoriaRepository extends JpaRepository<CategoriaEntity, Long> {
    /** En el orden elegido a mano: por grupos, y al final las que no tienen. */
    @Query("select c from CategoriaEntity c left join fetch c.grupo g where c.user.id = :userId " +
            "order by case when g.id is null then 1 else 0 end, g.orden, g.id, c.orden, c.id")
    List<CategoriaEntity> findOrdenadas(@Param("userId") UUID userId);

    Optional<CategoriaEntity> findByIdAndUserId(Long id, UUID userId);

    /** Categorías del mismo grupo, para repartir los colores de la paleta sin repetir. */
    List<CategoriaEntity> findByUserIdAndTipo(UUID userId, TipoMovimientoEnum tipo);
}