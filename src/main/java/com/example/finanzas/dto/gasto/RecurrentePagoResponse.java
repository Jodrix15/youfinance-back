package com.example.finanzas.dto.gasto;

import com.example.finanzas.model.Gastos.PagoRecurrente;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param mes         mes que se paga, como "2026-11".
 * @param movimientos más de uno si el movimiento se partió; el importe es la suma de todos.
 */
public record RecurrentePagoResponse(
        String mes,
        Long transaccionId,
        LocalDate fecha,
        BigDecimal importe,
        Long cuentaId,
        String cuentaNombre,
        String descripcion,
        int movimientos
) {
    public static RecurrentePagoResponse from(PagoRecurrente p) {
        return new RecurrentePagoResponse(p.mes().toString(), p.transaccionId(), p.fecha(), p.importe(),
                p.cuentaId(), p.cuentaNombre(), p.descripcion(), p.movimientos());
    }
}
