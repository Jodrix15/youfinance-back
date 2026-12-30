package com.example.finanzas.dto.movimiento;

import java.math.BigDecimal;
import java.util.List;

/**
 * Una página de movimientos más el resumen (totales) del conjunto filtrado
 * completo, no solo de la página, para que los KPIs sean correctos.
 * {@code dias} trae los totales de los días que asoman en la página, también
 * completos aunque el día siga en otra; va vacía si no se ordena por fecha.
 */
public record MovimientosPageResponse(
        List<MovimientoResponse> contenido,
        int pagina,
        int size,
        long totalElementos,
        int totalPaginas,
        BigDecimal ingresos,
        BigDecimal gastos,
        BigDecimal inversiones,
        BigDecimal diferencia,
        List<TotalDiaResponse> dias
) {
}
