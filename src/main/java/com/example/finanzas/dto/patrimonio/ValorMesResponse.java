package com.example.finanzas.dto.patrimonio;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * @param valor     lo que valía al acabar el mes, sin el efectivo; null si no se sabe.
 * @param heredado  ese mes no se apuntó nada: es el último valor de un mes anterior.
 */
public record ValorMesResponse(YearMonth mes, BigDecimal valor, boolean heredado) {
}
