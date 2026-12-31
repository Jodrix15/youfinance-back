package com.example.finanzas.dto.inversion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cuánto han rendido las posiciones, sin contar el efectivo.
 *
 * @param desde  primer día con datos; null = todavía no hay ninguno.
 * @param total  de todo o del año pedido.
 * @param anios  cada año con datos, del más antiguo al más reciente.
 * @param meses  cada mes con datos, en el mismo orden.
 */
public record RendimientoResponse(LocalDate desde, Total total, List<Periodo> anios, List<Periodo> meses) {

    /**
     * {@code ganado} = valor + cobrado + vendido + comisiones + impuestos. Los porcentajes
     * son null si no se pueden calcular; los anuales, también si hay menos de un año.
     *
     * @param valor             lo que ha subido o bajado lo que se tenía.
     * @param cobrado           dividendos e intereses.
     * @param vendido           lo cobrado por lo vendido menos lo que costó.
     * @param comisiones        negativo.
     * @param impuestos         negativo.
     * @param rentabilidad      la de las inversiones: no influye cuándo se aportó (TWR).
     * @param rentabilidadDinero la del dinero metido: cuenta cuándo y cuánto se aportó (TIR).
     */
    public record Total(
            BigDecimal ganado,
            BigDecimal valor,
            BigDecimal cobrado,
            BigDecimal vendido,
            BigDecimal comisiones,
            BigDecimal impuestos,
            BigDecimal rentabilidad,
            BigDecimal rentabilidadAnual,
            BigDecimal rentabilidadDinero,
            BigDecimal rentabilidadDineroAnual
    ) {}

    /**
     * @param mes    null en los años.
     * @param gastos comisiones e impuestos, negativo.
     */
    public record Periodo(int anio, Integer mes, BigDecimal rentabilidad, BigDecimal ganado, BigDecimal gastos) {}
}
