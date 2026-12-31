package com.example.finanzas.dto.patrimonio;

import java.math.BigDecimal;
import java.util.List;

/** Todo lo que hay hoy en la sección Cuentas. Los totales no incluyen lo excluido. */
public record PatrimonioResponse(
        BigDecimal neto,
        BigDecimal activos,
        BigDecimal deudas,
        List<GrupoResponse> grupos,
        List<ElementoPatrimonioResponse> elementos
) {
}
