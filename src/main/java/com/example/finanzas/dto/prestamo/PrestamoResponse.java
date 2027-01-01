package com.example.finanzas.dto.prestamo;

import com.example.finanzas.model.PrestamoEntity;
import com.example.finanzas.model.TransaccionEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * @param pendiente  lo que falta por volver; 0 si se ha dado por perdido.
 * @param perdido    lo que se ha dado por perdido.
 * @param movimiento gasto con el que salió; null si no está apuntado.
 * @param cobros     ingresos con los que ha vuelto, primero los últimos.
 */
public record PrestamoResponse(
        Long id,
        String quien,
        String motivo,
        BigDecimal importe,
        LocalDate fecha,
        LocalDate prevista,
        LocalDate perdidoEl,
        BigDecimal devuelto,
        BigDecimal pendiente,
        BigDecimal perdido,
        Movimiento movimiento,
        List<Movimiento> cobros
) {
    public record Movimiento(Long id, String descripcion, LocalDate fecha, BigDecimal importe, String cuentaNombre) {

        static Movimiento from(TransaccionEntity t) {
            return new Movimiento(t.getId(), t.getDescripcion(), t.getFechaTransaccion(), t.getImporte(),
                    t.getCuenta().getNombreCuenta());
        }
    }

    public static PrestamoResponse from(PrestamoEntity p) {
        return new PrestamoResponse(p.getId(), p.getQuien(), p.getMotivo(), p.getImporte(), p.getFecha(),
                p.getPrevista(), p.getPerdidoEl(), p.devuelto(), p.pendiente(), p.perdido(),
                p.getTransaccion() == null ? null : Movimiento.from(p.getTransaccion()),
                p.getCobros().stream().map(c -> Movimiento.from(c.getTransaccion()))
                        .sorted(Comparator.comparing(Movimiento::fecha).thenComparing(Movimiento::id).reversed())
                        .toList());
    }
}
