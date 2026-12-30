package com.example.finanzas.dto.importacion;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Movimiento leído de un CSV, todavía sin guardar.
 *
 * @param linea            línea del archivo, para poder localizarlo.
 * @param importe          con signo: negativo si el dinero sale de la cuenta.
 * @param posibleRepetido  ya hay en la cuenta un movimiento que parece el mismo.
 */
public record MovimientoLeidoResponse(
        int linea,
        LocalDate fecha,
        String descripcion,
        BigDecimal importe,
        boolean posibleRepetido
) {
}
