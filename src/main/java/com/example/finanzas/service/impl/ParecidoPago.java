package com.example.finanzas.service.impl;

import com.example.finanzas.model.Gastos.GastoRecurrenteEntity;
import com.example.finanzas.model.TransaccionEntity;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cuánto se parece un gasto al pago de un recurrente en un mes. Solo ordena y
 * sugiere: enlazar lo decide siempre el usuario.
 */
record ParecidoPago(GastoRecurrenteEntity recurrente, TransaccionEntity movimiento,
                    boolean mismoImporte, boolean mismoTexto, boolean mismaCategoria, long dias) {

    private static final int DIAS_CON_MISMO_IMPORTE = 5;
    private static final int DIAS_CON_MISMO_TEXTO = 10;
    private static final Set<String> SIN_VALOR = Set.of("del", "los", "las", "una", "por", "con", "para");

    /** De más a menos parecido. */
    static final Comparator<ParecidoPago> MEJOR_PRIMERO = Comparator.comparingInt(ParecidoPago::puntos).reversed()
            .thenComparingLong(ParecidoPago::dias)
            .thenComparing(p -> p.movimiento.getId());

    static ParecidoPago entre(GastoRecurrenteEntity g, YearMonth mes, TransaccionEntity t) {
        BigDecimal previsto = g.getImporteCobradoEnMes(mes);
        LocalDate cobro = g.getCobroEnMes(mes).orElse(mes.atDay(1));
        return new ParecidoPago(g, t,
                previsto.signum() > 0 && previsto.compareTo(t.getImporte().abs()) == 0,
                textoParecido(g, t.getDescripcion()),
                t.getCategoria() != null && t.getCategoria().getId().equals(g.getCategoria().getId()),
                Math.abs(ChronoUnit.DAYS.between(cobro, t.getFechaTransaccion())));
    }

    boolean sugerido() {
        return mismoImporte && dias <= DIAS_CON_MISMO_IMPORTE || mismoTexto && dias <= DIAS_CON_MISMO_TEXTO;
    }

    private int puntos() {
        return (sugerido() ? 10 : 0) + (mismoTexto ? 4 : 0) + (mismoImporte ? 3 : 0) + (mismaCategoria ? 1 : 0);
    }

    /** Lleva el nombre del recurrente, o el mismo texto que un pago que ya se enlazó antes. */
    private static boolean textoParecido(GastoRecurrenteEntity g, String descripcion) {
        List<String> texto = palabras(descripcion);
        if (texto.isEmpty()) {
            return false;
        }
        List<String> nombre = palabras(g.getNombre());
        return !nombre.isEmpty() && texto.containsAll(nombre)
                || g.getPagos().values().stream().anyMatch(p -> palabras(p.descripcion()).equals(texto));
    }

    /** Palabras de tres letras o más, sin tildes ni cifras (el número de recibo cambia cada mes). */
    private static List<String> palabras(String texto) {
        if (texto == null) {
            return List.of();
        }
        String limpio = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return Arrays.stream(limpio.split("[^a-z]+"))
                .filter(p -> p.length() >= 3 && !SIN_VALOR.contains(p))
                .collect(Collectors.toList());
    }
}
