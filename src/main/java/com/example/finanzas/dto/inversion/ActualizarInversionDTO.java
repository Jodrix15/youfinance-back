package com.example.finanzas.dto.inversion;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Actualización de una inversión. Todos los campos son opcionales, pero debe
 * indicarse al menos uno:
 *  - aportacion: se SUMA al capital aportado y al capital total.
 *  - valorActual: FIJA el capital total (valor/ganancia actual del momento).
 *  - cantidad y precio: el valor pasa a ser su producto. Con cantidad puede llegar solo el precio.
 * Si se envían aportación y valor, primero se aplica la aportación y después se fija el valor actual.
 *
 * @param nombre        nuevo nombre del activo; null = no cambia, vacío = se quita.
 * @param desdeEfectivo si es true y la posición está en una cuenta, la aportación
 *                      se descuenta del efectivo de esa cuenta.
 * @param fecha         día de la aportación, para el movimiento de efectivo; null = hoy.
 * @param codigo        ISIN o símbolo; null = no cambia, vacío = se quita.
 * @param noCotiza      true = el valor se escribe a mano: quita la cantidad y el precio.
 * @param precioAutomatico true = el precio es el último cierre del ISIN; false o un precio = a mano; null = no cambia.
 */
public record ActualizarInversionDTO(
        @PositiveOrZero BigDecimal aportacion,
        @PositiveOrZero BigDecimal valorActual,
        Boolean desdeEfectivo,
        @Size(max = 120) String nombre,
        LocalDate fecha,
        Long categoriaId,
        @Size(max = 20) String codigo,
        @Positive @Digits(integer = 15, fraction = 10) BigDecimal cantidad,
        @Positive @Digits(integer = 15, fraction = 8) BigDecimal precio,
        Boolean noCotiza,
        Boolean precioAutomatico
) {}
