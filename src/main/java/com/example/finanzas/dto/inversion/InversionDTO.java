package com.example.finanzas.dto.inversion;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Alta de una posición.
 *
 * @param nombre        activo concreto (p. ej. "MSCI World"). Opcional.
 * @param capitalTotal  valor actual. Obligatorio sin cantidad; con ella se calcula y se ignora.
 * @param cuentaId      cuenta de inversión donde está la posición. Opcional.
 * @param desdeEfectivo si es true (y hay cuenta), el capital aportado se descuenta
 *                      del efectivo de la cuenta con un movimiento de tipo INVERSION.
 *                      False para dar de alta posiciones que ya tenías.
 * @param fecha         día de la aportación, para el movimiento de efectivo; null = hoy.
 * @param codigo        ISIN o símbolo. Opcional.
 * @param cantidad      unidades; va siempre con el precio de una.
 * @param noCotiza      true si no tiene precio de mercado y su valor se escribe a mano.
 * @param precioAutomatico true = el precio es el último cierre del ISIN de {@code codigo}; el que se mande se ignora.
 */
public record InversionDTO(
        @NotNull Long categoriaId,
        @Size(max = 120) String nombre,
        @NotNull @Positive BigDecimal capitalAportado,
        @PositiveOrZero BigDecimal capitalTotal,
        Long cuentaId,
        Boolean desdeEfectivo,
        LocalDate fecha,
        @Size(max = 20) String codigo,
        @Positive @Digits(integer = 15, fraction = 10) BigDecimal cantidad,
        @Positive @Digits(integer = 15, fraction = 8) BigDecimal precio,
        Boolean noCotiza,
        Boolean precioAutomatico
) {}
