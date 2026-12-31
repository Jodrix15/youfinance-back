package com.example.finanzas.dto.importacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Movimiento leído de un CSV, todavía sin guardar.
 *
 * @param linea            línea del archivo, para poder localizarlo.
 * @param importe          con signo: negativo si el dinero sale de la cuenta.
 * @param deHucha          el banco dice que es de una hucha, aunque no diga cuál.
 * @param posibleRepetido  ya hay en la cuenta un movimiento que parece el mismo.
 * @param parejas          de otra cuenta: mismo importe, signo contrario y pocos días de diferencia.
 * @param recordada        cuenta que el usuario pidió recordar para este texto. Null = ninguna.
 */
public record MovimientoLeidoResponse(
        int linea,
        LocalDate fecha,
        String descripcion,
        BigDecimal importe,
        boolean deHucha,
        boolean posibleRepetido,
        List<Pareja> parejas,
        Recordada recordada
) {
    /**
     * Posible otra mitad de la transferencia, apuntada en otra cuenta como gasto o ingreso.
     */
    public record Pareja(Long cuentaId, Long movimientoId, LocalDate fecha, String descripcion, String categoria) {
    }

    public record Recordada(Long id, Long cuentaId) {
    }
}
