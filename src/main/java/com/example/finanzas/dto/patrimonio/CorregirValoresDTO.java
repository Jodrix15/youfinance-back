package com.example.finanzas.dto.patrimonio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Valores al acabar cada mes, sin el efectivo. Un valor null quita la corrección de ese mes. */
public record CorregirValoresDTO(@NotEmpty List<@Valid @NotNull Mes> meses) {

    public record Mes(
            @NotNull YearMonth mes,
            @PositiveOrZero(message = "El valor no puede ser negativo")
            @Digits(integer = 12, fraction = 2, message = "El valor no es válido") BigDecimal valor
    ) {
    }
}
