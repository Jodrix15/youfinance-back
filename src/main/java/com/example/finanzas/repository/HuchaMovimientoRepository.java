package com.example.finanzas.repository;

import com.example.finanzas.model.HuchaMovimientoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface HuchaMovimientoRepository extends JpaRepository<HuchaMovimientoEntity, Long> {

    List<HuchaMovimientoEntity> findByHuchaId(Long huchaId);

    List<HuchaMovimientoEntity> findByTraspasoId(String traspasoId);

    /** El lado que da de cada paso entre dos huchas de la cuenta. */
    @Query("select m from HuchaMovimientoEntity m join fetch m.hucha h where h.cuenta.id = :cuentaId "
            + "and m.traspasoId is not null and m.importe < 0")
    List<HuchaMovimientoEntity> salidasDeTraspasos(@Param("cuentaId") Long cuentaId);

    @Query("select coalesce(sum(m.importe), 0) from HuchaMovimientoEntity m where m.hucha.id = :huchaId")
    BigDecimal sumaDeHucha(@Param("huchaId") Long huchaId);

    @Query("select m.hucha.id, sum(m.importe) from HuchaMovimientoEntity m "
            + "where m.hucha.user.id = :userId group by m.hucha.id")
    List<Object[]> sumaPorHucha(@Param("userId") UUID userId);

    /** Lo que el banco puede enseñar en el extracto de la cuenta: entre dos huchas o al crearlas no hay nada. */
    @Query("select m from HuchaMovimientoEntity m where m.hucha.cuenta.id = :cuentaId and m.traspasoId is null "
            + "and m.origen <> com.example.finanzas.model.HuchaMovimientoEntity.Origen.INICIAL")
    List<HuchaMovimientoEntity> deExtracto(@Param("cuentaId") Long cuentaId);

    /** Todos los de una cuenta, primero los últimos. Entre dos huchas, solo el lado que recibe. */
    @Query("select m from HuchaMovimientoEntity m join fetch m.hucha h where h.cuenta.id = :cuentaId "
            + "and (m.traspasoId is null or m.importe > 0) order by m.fecha desc, m.id desc")
    List<HuchaMovimientoEntity> deCuenta(@Param("cuentaId") Long cuentaId);

    @Query("select coalesce(sum(m.importe), 0) from HuchaMovimientoEntity m "
            + "where m.hucha.user.id = :userId and m.enPresupuesto = true and m.fecha between :desde and :hasta")
    BigDecimal apartadoEntre(@Param("userId") UUID userId, @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
}
