package com.example.finanzas.dto.movimiento;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Filtros de la lista de movimientos. Lo que llega a null o vacío no filtra; de
 * los que admiten varios valores basta con que coincida uno.
 *
 * @param importeMin sin signo: 50 vale para un gasto y para un ingreso de 50.
 */
public record FiltroMovimientos(
        List<TipoMovimientoEnum> tipo,
        List<Long> cuentaId,
        List<Long> categoriaId,
        Integer anio,
        Integer mes,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
        BigDecimal importeMin,
        BigDecimal importeMax,
        String q
) {
    public FiltroMovimientos {
        tipo = tipo == null ? List.of() : List.copyOf(tipo);
        cuentaId = cuentaId == null ? List.of() : List.copyOf(cuentaId);
        categoriaId = categoriaId == null ? List.of() : List.copyOf(categoriaId);
    }

    public static FiltroMovimientos delPeriodo(Integer anio, Integer mes) {
        return new FiltroMovimientos(null, null, null, anio, mes, null, null, null, null, null);
    }
}
