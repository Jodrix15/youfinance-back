package com.example.finanzas.dto.patrimonio;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Solo cambia lo que llega; null = se queda como está.
 *
 * @param grupoId     0 = vuelve al grupo de su tipo.
 * @param saldoActual solo cuentas corrientes: corrige el saldo de partida para que el de hoy sea este.
 */
public record CambiarElementoDTO(
        @Size(max = 120, message = "El nombre es demasiado largo") String nombre,
        Boolean oculta,
        Boolean excluida,
        Long grupoId,
        @Digits(integer = 12, fraction = 2, message = "El saldo no es válido") BigDecimal saldoActual
) {
}
