package com.example.finanzas.dto.inversion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Rentabilidad acumulada día a día. Empieza en 0; aportar o retirar no la mueve.
 *
 * @param inicioPedido el día en que empieza el periodo, aunque los datos empiecen después.
 * @param fechas       vacío si todavía no hay datos.
 */
public record EvolucionRendimientoResponse(
        LocalDate inicioPedido,
        List<LocalDate> fechas,
        List<BigDecimal> valores,
        BigDecimal ganado
) {}
