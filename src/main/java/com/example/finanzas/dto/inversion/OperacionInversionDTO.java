package com.example.finanzas.dto.inversion;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Compra o venta de parte de una posición.
 *
 * @param cantidad      unidades y precio de cada una, si la posición tiene cantidad.
 * @param importe       dinero que entra o sale, si no la tiene.
 * @param desdeEfectivo en una compra, false = no descontarla del efectivo de la cuenta.
 *                      Una venta siempre deja el dinero en la cuenta, si la hay.
 * @param fecha         null = hoy.
 * @param comision      opcional. En una compra sube lo que cuesta; en una venta baja lo que se cobra.
 * @param impuestos     opcional, igual que la comisión.
 */
public record OperacionInversionDTO(
        @NotNull(message = "Indica si es una compra o una venta") Tipo tipo,
        @Positive @Digits(integer = 15, fraction = 10) BigDecimal cantidad,
        @Positive @Digits(integer = 15, fraction = 8) BigDecimal precio,
        @Positive @Digits(integer = 15, fraction = 2) BigDecimal importe,
        Boolean desdeEfectivo,
        LocalDate fecha,
        @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal comision,
        @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal impuestos
) {
    public enum Tipo { COMPRA, VENTA }
}
