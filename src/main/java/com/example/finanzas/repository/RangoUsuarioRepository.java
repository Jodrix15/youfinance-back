package com.example.finanzas.repository;

import com.example.finanzas.model.RangoUsuarioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface RangoUsuarioRepository extends JpaRepository<RangoUsuarioEntity, UUID> {

    /** Pone en fila las peticiones del mismo usuario que van a guardar: a la vez se bloquearían entre ellas. */
    @Query(value = "select count(*) from users where id = :userId for update", nativeQuery = true)
    int esperarTurno(@Param("userId") String userId);

    /** Igual que al conseguir un trofeo: si ya está, no hace nada. */
    @Modifying
    @Query(value = "insert ignore into rango_usuario "
            + "(user_id, inicial, inicial_mes, mejor, mejor_mes, visto, primera_vez) "
            + "values (:userId, :inicial, :mes, :mejor, :mejorMes, :inicial, :primeraVez)", nativeQuery = true)
    void empezar(@Param("userId") String userId, @Param("inicial") int inicial, @Param("mes") LocalDate mes,
                 @Param("mejor") int mejor, @Param("mejorMes") LocalDate mejorMes,
                 @Param("primeraVez") boolean primeraVez);

    @Modifying
    @Query("update RangoUsuarioEntity r set r.primeraVez = false, "
            + "r.visto = case when r.visto < :nivel then :nivel else r.visto end where r.userId = :userId")
    void marcarVisto(@Param("userId") UUID userId, @Param("nivel") int nivel);
}
