package com.example.finanzas.dto.patrimonio;

import com.example.finanzas.model.enums.PlataformaInversionEnum;
import com.example.finanzas.model.enums.TipoDeudaEnum;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una fila de la sección Cuentas: una cuenta, una deuda o las posiciones sin cuenta.
 *
 * @param clave       "c-12" (cuenta), "d-3" (deuda) o "i-0" (posiciones sin cuenta).
 * @param id          id de la cuenta o de la deuda; null en las posiciones sin cuenta.
 * @param grupo       grupo en el que sale: el suyo o el de su tipo.
 * @param valor       saldo, valor con efectivo o lo que queda por pagar (en positivo).
 * @param actualizado último movimiento, último valor apuntado o último cambio de la deuda; null si no hay.
 */
public record ElementoPatrimonioResponse(
        String clave,
        Long id,
        ClaseElemento clase,
        String nombre,
        String grupo,
        PlataformaInversionEnum plataforma,
        TipoDeudaEnum tipoDeuda,
        String acreedor,
        BigDecimal valor,
        LocalDate actualizado,
        boolean oculta,
        boolean excluida,
        LocalDate cerradaEl
) {
}
