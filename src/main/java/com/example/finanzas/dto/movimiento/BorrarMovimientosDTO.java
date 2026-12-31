package com.example.finanzas.dto.movimiento;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BorrarMovimientosDTO(
        @NotEmpty(message = "Elige al menos un movimiento")
        @Size(max = 500, message = "No se pueden borrar más de 500 movimientos a la vez")
        List<@NotNull(message = "Falta el id de un movimiento") Long> ids
) {
}
