package com.example.finanzas.dto.movimiento;

import com.example.finanzas.model.Gastos.PagoRecurrente;
import com.example.finanzas.model.PrestamoEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Transacción "global" (incluye el nombre de la cuenta) para el histórico.
 *
 * @param pagoDe recurrente que paga; null si no está enlazado con ninguno.
 * @param huchaId hucha con la que se ha pagado; null si salió de lo libre.
 * @param propio la parte que es gasto o ingreso del usuario, con signo.
 * @param deben  quién debe parte de este gasto; vacía si nadie.
 * @param devolucionDe préstamo que devuelve este ingreso; null si no es una devolución.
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
        String huchaNombre,
        BigDecimal propio,
        List<Deben> deben,
        DevolucionDe devolucionDe
) {
    public record Deben(Long prestamoId, String quien, BigDecimal importe, BigDecimal pendiente, BigDecimal perdido) {
    }

    public record DevolucionDe(Long prestamoId, String quien) {
    }

    public static MovimientoResponse from(TransaccionEntity t, PagoRecurrente pago, List<PrestamoEntity> prestados,
                                          PrestamoEntity devuelve) {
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
                t.getHucha() != null ? t.getHucha().getNombre() : null,
                t.getPropio(),
                prestados.stream()
                        .map(p -> new Deben(p.getId(), p.getQuien(), p.getImporte(), p.pendiente(), p.perdido()))
                        .toList(),
                devuelve != null ? new DevolucionDe(devuelve.getId(), devuelve.getQuien()) : null
        );
    }
}
