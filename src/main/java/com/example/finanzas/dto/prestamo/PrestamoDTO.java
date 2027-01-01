package com.example.finanzas.dto.prestamo;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param cuentaId solo al crearlo: cuenta de la que sale el dinero. Null = ya está apuntado o es antiguo,
 *                 y no se crea ningún movimiento.
 */
public record PrestamoDTO(
        @NotBlank(message = "Escribe quién te lo debe") @Size(max = 80) String quien,
        @Size(max = 255) String motivo,
        @NotNull(message = "El importe es obligatorio") @Digits(integer = 12, fraction = 2)
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe,
        @NotNull(message = "La fecha es obligatoria") LocalDate fecha,
        LocalDate prevista,
        Long cuentaId
) {
}
