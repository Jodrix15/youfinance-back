package com.example.finanzas.dto.hucha;

import com.example.finanzas.model.HuchaMovimientoEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lo que entra o sale de una hucha, visto desde su cuenta.
 *
 * @param importe positivo si entra en la hucha.
 * @param desde   si viene de otra hucha, su nombre.
 */
public record MovimientoDeHuchaResponse(
        Long id,
        Long huchaId,
        String huchaNombre,
        LocalDate fecha,
        BigDecimal importe,
        String descripcion,
        HuchaMovimientoEntity.Origen origen,
        String desde
) {
}
