package com.example.finanzas.dto.movimiento;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Totales de un día dentro del conjunto filtrado. {@code total} es ingresos
 * menos gastos, igual que la diferencia de los KPIs; es null si ese día solo
 * hay transferencias (o apuntes de inversión), que no son ni una cosa ni otra.
 */
public record TotalDiaResponse(LocalDate fecha, long movimientos, BigDecimal total) {
}
