package com.example.finanzas.dto.Deuda;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Pago de una deuda desde una cuenta: se registra como gasto en esa cuenta y
 * suma a lo pagado de la deuda.
 */
public record PagoDeudaDTO(
        @NotNull(message = "La cuenta es obligatoria") Long cuentaId,
        @NotNull(message = "La categoría es obligatoria") Long categoriaId,
        @NotNull(message = "El importe es obligatorio")
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe,
        @NotNull(message = "La fecha es obligatoria") LocalDate fecha
) {
}
