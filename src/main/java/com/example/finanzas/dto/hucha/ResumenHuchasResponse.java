package com.example.finanzas.dto.hucha;

import java.math.BigDecimal;
import java.util.List;

/**
 * @param huchas       en su orden, también las archivadas.
 * @param cuentas      corrientes abiertas, con lo que tienen libre.
 * @param previstoMes  suma de lo que se piensa apartar en las que aún no han llegado a su meta.
 * @param apartadoMes  lo que ha entrado este mes contando para el presupuesto, menos lo que ha salido.
 * @param haceFaltaMes suma de lo que hace falta al mes para llegar a tiempo.
 */
public record ResumenHuchasResponse(
        List<HuchaResponse> huchas,
        List<CuentaHuchas> cuentas,
        BigDecimal previstoMes,
        BigDecimal apartadoMes,
        BigDecimal haceFaltaMes
) {
    /** @param libre saldo menos lo que hay en sus huchas; negativo si hay más en huchas que en la cuenta. */
    public record CuentaHuchas(
            Long id,
            String nombre,
            BigDecimal saldo,
            BigDecimal enHuchas,
            BigDecimal libre,
            boolean paraHuchas
    ) {
    }
}
