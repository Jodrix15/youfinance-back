package com.example.finanzas.dto.dashboard;

import java.math.BigDecimal;

/** Todas las cifras de la tarjeta de resumen del dashboard, en una sola respuesta. */
public record ResumenDashboardResponse(
        BigDecimal patrimonioNeto,
        BigDecimal capitalCuentas,
        BigDecimal capitalInversion,
        BigDecimal capitalDeuda,
        BigDecimal gastoFijoProximoMes
) {
}
