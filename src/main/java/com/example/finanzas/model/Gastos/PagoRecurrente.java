package com.example.finanzas.model.Gastos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Un mes pagado, con los datos de su movimiento. El importe viene con signo, como se guarda.
 * Si el movimiento se partió, el importe es la suma y el resto, lo de la primera parte.
 */
public record PagoRecurrente(
        Long recurrenteId,
        String recurrenteNombre,
        LocalDate primerDia,
        Long transaccionId,
        LocalDate fecha,
        BigDecimal importeConSigno,
        Long cuentaId,
        String cuentaNombre,
        String descripcion,
        int parte,
        int movimientos
) {
    public PagoRecurrente(Long recurrenteId, String recurrenteNombre, LocalDate primerDia, Long transaccionId,
                          LocalDate fecha, BigDecimal importeConSigno, Long cuentaId, String cuentaNombre,
                          String descripcion, int parte) {
        this(recurrenteId, recurrenteNombre, primerDia, transaccionId, fecha, importeConSigno, cuentaId, cuentaNombre,
                descripcion, parte, 1);
    }

    /** Junta las partes de un mismo pago. */
    public PagoRecurrente con(PagoRecurrente otra) {
        PagoRecurrente primera = parte <= otra.parte ? this : otra;
        return new PagoRecurrente(primera.recurrenteId, primera.recurrenteNombre, primera.primerDia,
                primera.transaccionId, primera.fecha, importeConSigno.add(otra.importeConSigno), primera.cuentaId,
                primera.cuentaNombre, primera.descripcion, primera.parte, movimientos + otra.movimientos);
    }

    public YearMonth mes() {
        return YearMonth.from(primerDia);
    }

    public BigDecimal importe() {
        return importeConSigno.abs();
    }
}
