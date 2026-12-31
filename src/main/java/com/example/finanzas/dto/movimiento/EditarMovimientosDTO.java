package com.example.finanzas.dto.movimiento;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cambia uno o varios movimientos a la vez. Lo que llega a null no se toca.
 *
 * @param descripcion  vacía = se borra.
 * @param cuentaId     cuenta a la que pasan los movimientos.
 * @param otraCuentaId solo transferencias: la otra cuenta del traspaso.
 */
public record EditarMovimientosDTO(
        @NotEmpty(message = "Elige al menos un movimiento")
        @Size(max = 500, message = "No se pueden cambiar más de 500 movimientos a la vez")
        List<@NotNull(message = "Falta el id de un movimiento") Long> ids,
        LocalDate fecha,
        String descripcion,
        Long categoriaId,
        Long cuentaId,
        Long otraCuentaId,
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe
) {
}
