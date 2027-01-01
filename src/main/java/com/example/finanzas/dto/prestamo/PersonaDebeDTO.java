package com.example.finanzas.dto.prestamo;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** La parte de un gasto que debe una persona. */
public record PersonaDebeDTO(
        @NotBlank(message = "Escribe quién te lo debe") @Size(max = 80) String quien,
        @NotNull(message = "El importe es obligatorio") @Digits(integer = 12, fraction = 2)
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe
) {
}
