package com.example.finanzas.dto.hucha;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Una o varias huchas a la vez: o se crean todas o ninguna. */
public record CrearHuchasDTO(
        @NotEmpty(message = "Elige al menos una hucha")
        @Size(max = 20, message = "No se pueden crear más de 20 huchas a la vez")
        List<@NotNull @Valid Nueva> huchas
) {
    /**
     * @param guardado        lo que ya hay para ella.
     * @param faltaEnElSaldo  ese dinero no estaba contado en la cuenta: sube su saldo inicial.
     * @param todaLaCuenta    es el saldo entero de la cuenta; entonces no lleva {@code guardado}.
     */
    public record Nueva(
            @NotNull(message = "Elige la cuenta") Long cuentaId,
            @NotBlank(message = "Escribe un nombre") @Size(max = 80, message = "El nombre es demasiado largo") String nombre,
            @NotBlank(message = "Elige una imagen") @Size(max = 20) String imagen,
            @Positive(message = "La meta debe ser mayor que cero") BigDecimal meta,
            YearMonth fechaMeta,
            @PositiveOrZero(message = "La aportación no puede ser negativa") BigDecimal aportacionMes,
            boolean bajaAlGastar,
            @PositiveOrZero(message = "Lo guardado no puede ser negativo") BigDecimal guardado,
            boolean faltaEnElSaldo,
            boolean todaLaCuenta
    ) {
    }
}
