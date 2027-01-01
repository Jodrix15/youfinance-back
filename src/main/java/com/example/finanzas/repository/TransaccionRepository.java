package com.example.finanzas.repository;

import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface TransaccionRepository extends JpaRepository<TransaccionEntity, Long>, InsercionEnLote, BusquedaMovimientos {

    List<TransaccionEntity> findByUserId(UUID userId);

    boolean existsByCategoriaId(Long categoriaId);

    boolean existsByCuentaId(Long cuentaId);

    boolean existsByCategoriaIdAndTipoMovimientoAndCuentaTipo(
            Long categoriaId, TipoMovimientoEnum tipoMovimiento, TipoCuentaEnum cuentaTipo);

    /**
     * Movimientos de cada categoría del usuario y cuántos son ingresos en
     * cuentas de inversión, que solo admiten categorías de la familia Inversión.
     */
    @Query("select t.categoria.id, count(t), " +
            "sum(case when t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO " +
            "and t.cuenta.tipo = com.example.finanzas.model.enums.TipoCuentaEnum.INVERSION then 1 else 0 end) " +
            "from TransaccionEntity t " +
            "where t.user.id = :userId and t.categoria is not null " +
            "group by t.categoria.id")
    List<Object[]> contarPorCategoria(@Param("userId") UUID userId);

    @Modifying
    @Query("update TransaccionEntity t set t.categoria = :destino where t.categoria = :origen")
    void pasarACategoria(@Param("origen") CategoriaEntity origen, @Param("destino") CategoriaEntity destino);

    /** Gastos entre dos fechas, incluidas, que no son ya el pago de un recurrente. */
    @Query("select t from TransaccionEntity t join fetch t.cuenta left join fetch t.categoria "
            + "where t.user.id = :userId "
            + "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO "
            + "and t.fechaTransaccion between :desde and :hasta "
            + "and not exists (select 1 from RecurrentePagoEntity p where p.transaccion = t)")
    List<TransaccionEntity> gastosSinPagoDeRecurrente(@Param("userId") UUID userId,
                                                      @Param("desde") LocalDate desde,
                                                      @Param("hasta") LocalDate hasta);

    /** Los dos apuntes de una misma transferencia. */
    List<TransaccionEntity> findByTransferenciaId(String transferenciaId);

    /** ¿Alguna transferencia apunta a esta cuenta como contrapartida? */
    boolean existsByCuentaContrapartidaId(Long cuentaId);

    /**
     * Suma con signo de los movimientos de cada cuenta del usuario.
     * Base del saldo derivado: saldo = cuenta.saldoInicial + esta suma.
     */
    @Query("select t.cuenta.id, coalesce(sum(t.importe), 0) from TransaccionEntity t " +
            "where t.cuenta.user.id = :userId " +
            "group by t.cuenta.id")
    List<Object[]> sumaPorCuenta(@Param("userId") UUID userId);

    /** Suma con signo de cada cuenta y día: con ella se calcula el saldo de cualquier día pasado. */
    @Query("select t.cuenta.id, t.fechaTransaccion, sum(t.importe) from TransaccionEntity t " +
            "where t.cuenta.user.id = :userId and t.fechaTransaccion is not null " +
            "group by t.cuenta.id, t.fechaTransaccion")
    List<Object[]> sumaPorCuentaYDia(@Param("userId") UUID userId);

    /** Suma con signo de los movimientos de una sola cuenta. */
    @Query("select coalesce(sum(t.importe), 0) from TransaccionEntity t where t.cuenta.id = :cuentaId")
    BigDecimal sumaDeCuenta(@Param("cuentaId") Long cuentaId);

    /** Lo gastado con cada hucha del usuario, en negativo. */
    @Query("select t.hucha.id, sum(t.importe) from TransaccionEntity t " +
            "where t.hucha.user.id = :userId group by t.hucha.id")
    List<Object[]> gastadoPorHucha(@Param("userId") UUID userId);

    @Query("select coalesce(sum(t.importe), 0) from TransaccionEntity t where t.hucha.id = :huchaId")
    BigDecimal gastadoDeHucha(@Param("huchaId") Long huchaId);

    @Query("select t from TransaccionEntity t left join fetch t.categoria where t.hucha.id = :huchaId")
    List<TransaccionEntity> deHucha(@Param("huchaId") Long huchaId);

    @Query("select t from TransaccionEntity t left join fetch t.categoria left join fetch t.cuentaContrapartida "
            + "where t.cuenta.id = :cuentaId")
    List<TransaccionEntity> deCuenta(@Param("cuentaId") Long cuentaId);

    /** Fecha, tipo, parte propia, importe, transferencia, tipo de cuenta, si está excluida y tipo de la otra cuenta. */
    @Query("select t.fechaTransaccion, t.tipoMovimiento, t.propio, t.importe, t.transferenciaId, c.tipo, c.excluida, o.tipo " +
            "from TransaccionEntity t join t.cuenta c left join t.cuentaContrapartida o " +
            "where t.user.id = :userId and t.fechaTransaccion <= :hasta order by t.fechaTransaccion, t.id")
    List<Object[]> paraTrofeos(@Param("userId") UUID userId, @Param("hasta") LocalDate hasta);

    /** Todas las transacciones del usuario en una sola consulta (evita el N+1). */
    @Query("select t from TransaccionEntity t " +
            "join fetch t.cuenta left join fetch t.categoria " +
            "left join fetch t.cuentaContrapartida left join fetch t.hucha " +
            "where t.user.id = :userId order by t.id")
    List<TransaccionEntity> findAllByUserIdFetch(@Param("userId") UUID userId);

    /**
     * Totales por mes y tipo de un año (flujo de caja del dashboard).
     * Excluye transferencias: mover dinero entre cuentas propias no es flujo.
     */
    @Query("select month(t.fechaTransaccion), t.tipoMovimiento, coalesce(sum(t.propio), 0) " +
            "from TransaccionEntity t " +
            "where t.user.id = :userId and year(t.fechaTransaccion) = :anio " +
            "and t.tipoMovimiento <> com.example.finanzas.model.enums.TipoMovimientoEnum.TRANSFERENCIA " +
            "group by month(t.fechaTransaccion), t.tipoMovimiento")
    List<Object[]> totalesPorMesYTipo(@Param("userId") UUID userId, @Param("anio") Integer anio);

    /**
     * Total de gastos por categoría, con su color (widget de gastos por categoría).
     * Año y mes son opcionales: a null no filtran, así que sirven para el total
     * histórico y para un periodo concreto.
     */
    @Query("select coalesce(c.nombreCategoria, 'Otros'), c.color, coalesce(sum(abs(t.propio)), 0) " +
            "from TransaccionEntity t left join t.categoria c " +
            "where t.user.id = :userId and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO and t.propio <> 0 " +
            "and (:anio is null or year(t.fechaTransaccion) = :anio) " +
            "and (:mes is null or month(t.fechaTransaccion) = :mes) " +
            "group by c.nombreCategoria, c.color " +
            "order by sum(abs(t.propio)) desc")
    List<Object[]> gastosPorCategoria(@Param("userId") UUID userId,
                                      @Param("anio") Integer anio,
                                      @Param("mes") Integer mes);

    /**
     * Total de ingresos agrupados por familia (origenIngreso) de la categoría.
     * Los ingresos se guardan con importe positivo. Filtra opcionalmente por año/mes.
     * La familia puede venir null en categorías de ingreso aún sin clasificar.
     */
    @Query("select c.origenIngreso, coalesce(sum(t.propio), 0) " +
            "from TransaccionEntity t left join t.categoria c " +
            "where t.user.id = :userId " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO and t.propio <> 0 " +
            "and (:anio is null or year(t.fechaTransaccion) = :anio) " +
            "and (:mes is null or month(t.fechaTransaccion) = :mes) " +
            "group by c.origenIngreso")
    List<Object[]> ingresosPorFamilia(@Param("userId") UUID userId,
                                      @Param("anio") Integer anio,
                                      @Param("mes") Integer mes);

    /**
     * Ingresos por año, mes y familia de la categoría (para la curva de
     * evolución y su desglose). Devuelve solo los meses con ingresos; los
     * huecos se rellenan a cero en el servicio. La familia puede ser null:
     * categorías todavía sin clasificar.
     */
    @Query("select year(t.fechaTransaccion), month(t.fechaTransaccion), c.origenIngreso, coalesce(sum(t.propio), 0) " +
            "from TransaccionEntity t left join t.categoria c " +
            "where t.user.id = :userId " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO and t.propio <> 0 " +
            "group by year(t.fechaTransaccion), month(t.fechaTransaccion), c.origenIngreso " +
            "order by year(t.fechaTransaccion), month(t.fechaTransaccion)")
    List<Object[]> ingresosPorMesYFamilia(@Param("userId") UUID userId);

    /** Total de ingresos por categoría (nombre + familia + color), de mayor a menor. */
    @Query("select coalesce(c.nombreCategoria, 'Otros'), c.origenIngreso, c.color, coalesce(sum(t.propio), 0) " +
            "from TransaccionEntity t left join t.categoria c " +
            "where t.user.id = :userId " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO and t.propio <> 0 " +
            "and (:anio is null or year(t.fechaTransaccion) = :anio) " +
            "and (:mes is null or month(t.fechaTransaccion) = :mes) " +
            "group by c.nombreCategoria, c.origenIngreso, c.color " +
            "order by sum(t.propio) desc")
    List<Object[]> ingresosPorCategoria(@Param("userId") UUID userId,
                                        @Param("anio") Integer anio,
                                        @Param("mes") Integer mes);

    /**
     * Rendimientos por cuenta de inversión: suma de ingresos registrados en
     * cuentas de tipo INVERSION desde una fecha (incluida).
     */
    @Query("select t.cuenta.id, coalesce(sum(t.importe), 0) from TransaccionEntity t " +
            "where t.user.id = :userId " +
            "and t.cuenta.tipo = com.example.finanzas.model.enums.TipoCuentaEnum.INVERSION " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO " +
            "and t.fechaTransaccion >= :desde " +
            "group by t.cuenta.id")
    List<Object[]> ingresosCuentasInversionDesde(@Param("userId") UUID userId,
                                                 @Param("desde") LocalDate desde);

    /** Dividendos e intereses cobrados en cada cuenta de inversión y día. */
    @Query("select t.cuenta.id, t.fechaTransaccion, sum(t.importe) from TransaccionEntity t " +
            "where t.user.id = :userId and t.fechaTransaccion is not null " +
            "and t.cuenta.tipo = com.example.finanzas.model.enums.TipoCuentaEnum.INVERSION " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO " +
            "group by t.cuenta.id, t.fechaTransaccion")
    List<Object[]> ingresosDeInversionPorCuentaYDia(@Param("userId") UUID userId);

    /** Ingresos de una cuenta por año y mes desde una fecha (solo meses con datos). */
    @Query("select year(t.fechaTransaccion), month(t.fechaTransaccion), coalesce(sum(t.importe), 0) " +
            "from TransaccionEntity t " +
            "where t.cuenta.id = :cuentaId " +
            "and t.tipoMovimiento = com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO " +
            "and t.fechaTransaccion >= :desde " +
            "group by year(t.fechaTransaccion), month(t.fechaTransaccion)")
    List<Object[]> ingresosMensualesDeCuenta(@Param("cuentaId") Long cuentaId,
                                             @Param("desde") LocalDate desde);
}
