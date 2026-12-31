package com.example.finanzas.dto.patrimonio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Valores pasados. Cada serie tiene un valor por fecha; null = no se sabe (nunca 0).
 *
 * @param inicioPedido  desde cuándo se ha pedido; las fechas pueden empezar más tarde si no hay datos.
 * @param completoDesde primera fecha en la que se sabe el patrimonio entero.
 * @param faltan        de qué cuentas o deudas falta el valor en las fechas sin patrimonio.
 * @param cuentas       dinero en cuentas, con el efectivo de las de inversión.
 */
public record EvolucionResponse(
        LocalDate inicioPedido,
        LocalDate completoDesde,
        List<String> faltan,
        List<LocalDate> fechas,
        List<BigDecimal> total,
        List<BigDecimal> cuentas,
        List<BigDecimal> inversiones,
        List<BigDecimal> deudas,
        List<Serie> grupos,
        List<Serie> elementos
) {
    public record Serie(String clave, List<BigDecimal> valores) {
    }
}
