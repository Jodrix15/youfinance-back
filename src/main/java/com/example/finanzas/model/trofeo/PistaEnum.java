package com.example.finanzas.model.trofeo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static com.example.finanzas.model.trofeo.MetalEnum.*;

/**
 * Las pistas y sus trofeos, del más fácil al más difícil. Ninguna va por euros: así cuesta lo
 * mismo con cualquier sueldo. Los textos viven en el front.
 */
public enum PistaEnum {
    PASOS(false, hito("CUENTA"), hito("RECURRENTE"), hito("PRESUPUESTO")),
    MOVIMIENTOS(false, de(1, BRONCE), de(100, BRONCE), de(500, PLATA), de(1000, ORO), de(5000, PLATINO)),
    APUNTADOS(false, de(3, BRONCE), de(12, PLATA), de(24, ORO), de(60, PLATINO)),
    /** Mejor mes: qué parte de lo ingresado no se gastó. */
    AHORRO_MES(false, de(5, BRONCE), de(10, BRONCE), de(20, PLATA), de(40, ORO)),
    /** Lo mismo en los últimos 12 meses. */
    TASA_AHORRO(true, de(5, BRONCE), de(10, PLATA), de(20, ORO)),
    /** De los últimos 12 meses, en cuántos se ingresó más de lo que se gastó. */
    MESES_AHORRANDO(true, de(3, BRONCE), de(6, BRONCE), de(9, PLATA), de(12, ORO)),
    /** Meses de gasto que cubre el dinero de las cuentas corrientes. Lo invertido no cuenta. */
    COLCHON(true, de(1, BRONCE), de(2, BRONCE), de(3, PLATA), de(6, ORO), de(9, ORO), de(12, PLATINO)),
    /** Qué parte de lo ingresado en 12 meses se pasó a inversiones. */
    INVERSIONES(true, hito("PRIMERA"), de(5, BRONCE), de(10, PLATA), de(15, ORO), de(20, PLATINO)),
    DIVERSIFICACION(true, de(3, BRONCE), de(5, PLATA)),
    DEUDAS(false, de(25, BRONCE), de(50, PLATA), de(75, ORO), de(100, PLATINO)),
    HUCHAS(false, hito("PRIMERA"), de(1, BRONCE), de(3, PLATA), de(5, ORO));

    private record Escalon(String sufijo, Integer objetivo, MetalEnum metal) {
    }

    private final boolean viva;
    private final List<Trofeo> trofeos = new ArrayList<>();

    PistaEnum(boolean viva, Escalon... escalones) {
        this.viva = viva;
        for (Escalon e : escalones) {
            trofeos.add(new Trofeo(name() + "_" + e.sufijo, e.objetivo, e.metal, viva && e.objetivo != null));
        }
    }

    private static Escalon de(int objetivo, MetalEnum metal) {
        return new Escalon(String.valueOf(objetivo), objetivo, metal);
    }

    private static Escalon hito(String sufijo) {
        return new Escalon(sufijo, null, BRONCE);
    }

    public boolean esViva() {
        return viva;
    }

    public List<Trofeo> trofeos() {
        return List.copyOf(trofeos);
    }

    public static Stream<Trofeo> todos() {
        return Arrays.stream(values()).flatMap(p -> p.trofeos.stream());
    }
}
