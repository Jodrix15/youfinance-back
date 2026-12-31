package com.example.finanzas.dto.gasto;

import jakarta.validation.constraints.NotNull;

public record EnlazarPagoDTO(@NotNull(message = "Elige un movimiento") Long transaccionId) {
}
