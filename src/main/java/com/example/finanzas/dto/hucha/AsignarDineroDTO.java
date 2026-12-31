package com.example.finanzas.dto.hucha;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Mueve dinero dentro de una cuenta: de lo libre a una hucha, de una hucha a lo
 * libre o entre dos huchas. El lado que llega a null es lo libre.
 */
public record AsignarDineroDTO(
        Long desdeHuchaId,
        Long aHuchaId,
        @NotNull(message = "El importe es obligatorio")
        @Positive(message = "El importe debe ser mayor que cero")
        @Digits(integer = 12, fraction = 2, message = "Como mucho dos decimales") BigDecimal importe,
        @NotNull(message = "La fecha es obligatoria")
        @PastOrPresent(message = "La fecha no puede ser futura") LocalDate fecha,
        boolean enPresupuesto
) {
}
