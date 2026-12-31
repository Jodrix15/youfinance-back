package com.example.finanzas.dto.movimiento;

import com.example.finanzas.model.Gastos.PagoRecurrente;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Transacción "global" (incluye el nombre de la cuenta) para el histórico.
 *
 * @param pagoDe recurrente que paga; null si no está enlazado con ninguno.
 * @param huchaId hucha con la que se ha pagado; null si salió de lo libre.
 */
public record MovimientoResponse(
        Long id,
        Long cuentaId,
        String cuentaNombre,
        TipoMovimientoEnum tipoMovimiento,
        Long categoriaId,
        String categoriaNombre,
        BigDecimal importe,
        String descripcion,
        LocalDate fechaTransaccion,
        String transferenciaId,
        Long cuentaContrapartidaId,
        String cuentaContrapartidaNombre,
        PagoDeResponse pagoDe,
        Long huchaId,
        String huchaNombre
) {
    public static MovimientoResponse from(TransaccionEntity t, PagoRecurrente pago) {
        return new MovimientoResponse(
                t.getId(),
                t.getCuenta() != null ? t.getCuenta().getId() : null,
                t.getCuenta() != null ? t.getCuenta().getNombreCuenta() : null,
                t.getTipoMovimiento(),
                t.getCategoria() != null ? t.getCategoria().getId() : null,
                t.getCategoria() != null ? t.getCategoria().getNombreCategoria() : null,
                t.getImporte(),
                t.getDescripcion(),
                t.getFechaTransaccion(),
                t.getTransferenciaId(),
                t.getCuentaContrapartida() != null ? t.getCuentaContrapartida().getId() : null,
                t.getCuentaContrapartida() != null ? t.getCuentaContrapartida().getNombreCuenta() : null,
                PagoDeResponse.from(pago),
                t.getHucha() != null ? t.getHucha().getId() : null,
                t.getHucha() != null ? t.getHucha().getNombre() : null
        );
    }
}
