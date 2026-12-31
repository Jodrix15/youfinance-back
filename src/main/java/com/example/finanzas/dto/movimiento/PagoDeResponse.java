package com.example.finanzas.dto.movimiento;

import com.example.finanzas.model.Gastos.PagoRecurrente;

/** El recurrente y el mes ("2026-11") que paga un movimiento. */
public record PagoDeResponse(Long recurrenteId, String nombre, String mes) {
    public static PagoDeResponse from(PagoRecurrente p) {
        return p == null ? null : new PagoDeResponse(p.recurrenteId(), p.recurrenteNombre(), p.mes().toString());
    }
}
