package com.example.finanzas.dto.importacion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Los movimientos de varias cuentas y las huchas que hacen falta: o entra todo o no entra nada. */
public record ImportarCuentasDTO(
        @NotEmpty(message = "No hay movimientos que importar")
        @Size(max = 50, message = "Demasiadas cuentas de una vez")
        List<@NotNull @Valid Cuenta> cuentas
) {
    /** @param huchasNuevas las nombra {@code huchaNueva} en cada línea. */
    public record Cuenta(
            @NotNull(message = "Elige la cuenta") Long cuentaId,
            @Size(max = 20, message = "No se pueden crear más de 20 huchas a la vez") List<@NotNull @Valid HuchaNueva> huchasNuevas,
            @NotEmpty(message = "No hay movimientos que importar")
            @Size(max = 5000, message = "Demasiados movimientos de una vez")
            List<ImportarMovimientosDTO.@NotNull @Valid Linea> movimientos
    ) {
    }

    /** @param guardado lo que ya tenía antes de los movimientos del archivo. */
    public record HuchaNueva(
            @NotBlank(message = "Escribe un nombre") @Size(max = 80, message = "El nombre es demasiado largo") String nombre,
            @PositiveOrZero(message = "Lo guardado no puede ser negativo") BigDecimal guardado
    ) {
    }
}
