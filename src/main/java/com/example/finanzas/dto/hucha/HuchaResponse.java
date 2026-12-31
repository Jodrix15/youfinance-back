package com.example.finanzas.dto.hucha;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * @param guardado     todo lo que ha entrado menos lo que se ha vuelto a sacar, sin contar gastos.
 * @param gastado      gastos pagados con ella, en positivo.
 * @param disponible   lo que queda en ella ahora mismo.
 * @param avance       lo que cuenta para la meta: lo guardado o, si {@code bajaAlGastar}, lo disponible.
 * @param falta        hasta la meta; null sin meta.
 * @param haceFaltaMes al mes para llegar a tiempo; null si no se puede saber o ya no hace falta.
 * @param estado       compara lo que se piensa apartar con lo que hace falta. Es una cuenta, no una
 *                     previsión. Null si falta la meta, la fecha o la aportación.
 * @param mesesDeDiferencia meses que se adelanta o se retrasa; solo en ADELANTADA y EN_RIESGO.
 */
public record HuchaResponse(
        Long id,
        Long cuentaId,
        String cuentaNombre,
        String nombre,
        String imagen,
        BigDecimal meta,
        YearMonth fechaMeta,
        BigDecimal aportacionMes,
        boolean bajaAlGastar,
        boolean todaLaCuenta,
        LocalDate archivadaEl,
        BigDecimal guardado,
        BigDecimal gastado,
        BigDecimal disponible,
        BigDecimal avance,
        BigDecimal falta,
        BigDecimal haceFaltaMes,
        EstadoHucha estado,
        Integer mesesDeDiferencia
) {
    public enum EstadoHucha { CONSEGUIDA, ADELANTADA, EN_PLAZO, EN_RIESGO, FUERA_DE_PLAZO }
}
