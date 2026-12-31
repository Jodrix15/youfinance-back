package com.example.finanzas.dto.hucha;

import com.example.finanzas.model.HuchaMovimientoEntity;
import com.example.finanzas.model.TransaccionEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param saldoInicial solo en las que usan toda la cuenta: lo que había antes del primer apunte. Si no, 0.
 * @param apuntes      del más reciente al más antiguo.
 */
public record ActividadHuchaResponse(BigDecimal saldoInicial, List<Apunte> apuntes) {

    /**
     * @param movimientoId  apunte de la hucha; null si es un movimiento de la cuenta.
     * @param transaccionId movimiento de la cuenta; null si el dinero no salió de ella.
     * @param otraHucha     al pasar dinero entre dos huchas, el nombre de la otra.
     */
    public record Apunte(
            Long movimientoId,
            Long transaccionId,
            LocalDate fecha,
            BigDecimal importe,
            String descripcion,
            HuchaMovimientoEntity.Origen origen,
            boolean enPresupuesto,
            String otraHucha,
            String categoria
    ) {
        public static Apunte from(HuchaMovimientoEntity m, String otraHucha) {
            return new Apunte(m.getId(), null, m.getFecha(), m.getImporte(), m.getDescripcion(), m.getOrigen(),
                    m.isEnPresupuesto(), otraHucha, null);
        }

        public static Apunte from(TransaccionEntity t) {
            return new Apunte(null, t.getId(), t.getFechaTransaccion(), t.getImporte(), t.getDescripcion(), null,
                    false, null, t.getCategoria() != null ? t.getCategoria().getNombreCategoria() : null);
        }
    }
}
