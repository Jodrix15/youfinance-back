package com.example.finanzas.dto.Deuda;

import com.example.finanzas.model.DeudaCambioEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoCambioDeudaEnum;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param importe      lo que cambia lo pendiente: negativo en un pago.
 * @param cuentaNombre cuenta desde la que se pagó; null en los ajustes.
 */
public record DeudaCambioResponse(
        Long id,
        TipoCambioDeudaEnum tipo,
        LocalDate fecha,
        BigDecimal importe,
        String cuentaNombre
) {
    public static DeudaCambioResponse from(DeudaCambioEntity c) {
        TransaccionEntity t = c.getTransaccion();
        return new DeudaCambioResponse(c.getId(), c.getTipo(), c.getFechaReal(), c.getImporte(),
                t != null ? t.getCuenta().getNombreCuenta() : null);
    }
}
