package com.example.finanzas.dto.inversion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cuánto ha cambiado el precio en un periodo. No mide lo ganado: comprar o vender no lo cambia.
 *
 * @param total      el de todas las que tienen variación, con las unidades de hoy; null si ninguna.
 * @param posiciones solo las que tienen al menos dos precios que comparar.
 */
public record VariacionesResponse(LocalDate inicio, BigDecimal total, List<Variacion> posiciones) {

    /** @param desde día del precio de partida: posterior a {@code inicio} si antes no se sabía. */
    public record Variacion(Long inversionId, BigDecimal porcentaje, LocalDate desde) {
    }
}
