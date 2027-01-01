package com.example.finanzas.dto.trofeo;

import com.example.finanzas.dto.rango.RangoResponse;
import com.example.finanzas.model.trofeo.MetalEnum;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * @param cierre último mes terminado: los trofeos vivos se miran con él, no con el mes a medias
 * @param mejor  el rango más alto que ha tenido
 */
public record TrofeosResponse(
        int conseguidos,
        int total,
        YearMonth cierre,
        RangoResponse rango,
        Mejor mejor,
        List<Rango> rangos,
        List<Pista> pistas,
        Avisos avisos) {

    public enum Estado { SIN_CONSEGUIR, CONSEGUIDO, EN_RIESGO, EN_PAUSA }

    public record Mejor(int nivel, String nombre, YearMonth mes) {
    }

    public record Rango(int nivel, String nombre, int xpMinimo) {
    }

    /**
     * @param actual     por dónde va; null = todavía no se sabe
     * @param mesesFaltan meses terminados que faltan para poder calcularlo; 0 si ya se puede
     */
    public record Pista(String codigo, boolean viva, Double actual, int mesesFaltan, List<Uno> trofeos) {
    }

    public record Uno(String codigo, Integer objetivo, MetalEnum metal, int xp, boolean vivo,
                      LocalDate fecha, Estado estado) {
    }

    /**
     * Lo que todavía no se le ha enseñado.
     *
     * @param primeraVez   lo que ya contaba su historial al estrenar los trofeos
     * @param nivelAntes   rango del último aviso; menor que {@code nivelAhora} solo si ha subido
     */
    public record Avisos(boolean primeraVez, List<String> trofeos, int nivelAntes, int nivelAhora) {
    }
}
