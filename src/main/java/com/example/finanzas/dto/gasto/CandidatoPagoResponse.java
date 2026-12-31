package com.example.finanzas.dto.gasto;

import com.example.finanzas.model.TransaccionEntity;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Gasto sin enlazar que podría ser el pago. {@code sugerido}: se parece bastante, pero decide el usuario. */
public record CandidatoPagoResponse(
        Long transaccionId,
        LocalDate fecha,
        BigDecimal importe,
        String descripcion,
        String categoriaNombre,
        String cuentaNombre,
        boolean sugerido
) {
    public static CandidatoPagoResponse from(TransaccionEntity t, boolean sugerido) {
        return new CandidatoPagoResponse(t.getId(), t.getFechaTransaccion(), t.getImporte().abs(), t.getDescripcion(),
                t.getCategoria() != null ? t.getCategoria().getNombreCategoria() : null,
                t.getCuenta().getNombreCuenta(), sugerido);
    }
}
