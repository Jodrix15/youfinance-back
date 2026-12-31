package com.example.finanzas.dto.gasto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Pago nuevo: crea el gasto y lo enlaza.
 *
 * @param categoriaId null = la del recurrente.
 * @param descripcion vacía = el nombre del recurrente.
 */
public record ApuntarPagoDTO(
        @NotNull(message = "Falta el mes que se paga") YearMonth mes,
        @NotNull(message = "Elige la cuenta") Long cuentaId,
        Long categoriaId,
        @NotNull(message = "El importe es obligatorio")
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe,
        @NotNull(message = "La fecha es obligatoria") LocalDate fecha,
        @Size(max = 255, message = "La descripción es demasiado larga") String descripcion
) {
}
