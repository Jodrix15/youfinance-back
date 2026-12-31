package com.example.finanzas.dto.movimiento;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Reparte un movimiento entre varias categorías. Las partes tienen que sumar su importe. */
public record PartirMovimientoDTO(
        @NotNull(message = "Faltan las partes")
        @Size(min = 2, max = 20, message = "Un movimiento se parte entre 2 y 20 partes")
        List<@Valid @NotNull(message = "Falta una parte") Parte> partes
) {
    public record Parte(
            @NotNull(message = "Elige la categoría de cada parte") Long categoriaId,
            @NotNull(message = "Pon el importe de cada parte")
            @Positive(message = "El importe de cada parte debe ser mayor que cero")
            @Digits(integer = 13, fraction = 2, message = "El importe admite dos decimales") BigDecimal importe,
            @Size(max = 255, message = "La descripción es demasiado larga") String descripcion
    ) {
    }
}
