package com.example.finanzas.dto.prestamo;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una devolución: o el ingreso que ya está apuntado, o los datos para apuntarlo.
 *
 * @param transaccionId ingreso ya apuntado; entonces lo demás no se usa.
 */
public record CobroDTO(
        Long transaccionId,
        Long cuentaId,
        @Digits(integer = 12, fraction = 2)
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe,
        LocalDate fecha
) {
}
