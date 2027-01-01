package com.example.finanzas.service.impl;

import com.example.finanzas.dto.trofeo.TrofeosResponse.Estado;
import com.example.finanzas.model.trofeo.PistaEnum;
import com.example.finanzas.model.trofeo.RangoEnum;
import com.example.finanzas.model.trofeo.Trofeo;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Recorre el historial mes a mes y dice qué trofeos hay, desde cuándo y con qué rango. No lee ni
 * guarda nada: con los mismos datos da siempre lo mismo.
 *
 * <ul>
 *   <li>Los que son para siempre se quedan con la fecha en que pasó.</li>
 *   <li>Los vivos se miran al terminar cada mes. Un mes por debajo es un margen (en riesgo); al
 *       segundo seguido quedan en pausa y no suman. Al recuperarlos vuelven solos.</li>
 *   <li>El rango sube en cuanto hay puntos y baja como mucho un nivel por mes terminado.</li>
 * </ul>
 */
class CalculoTrofeos {

    static final int VENTANA = 12;
    private static final int MINIMO_PARA_COLCHON = 3;
    private static final double EPS = 1e-9;

    /** Lo que pasó en un mes. {@code saldo} es el dinero en cuentas corrientes al terminarlo. */
    static final class Mes {
        double ingresos;
        double gastos;
        double invertido;
        double saldo;
        int movimientos;

        boolean ahorra() {
            return ingresos > gastos + EPS;
        }
    }

    /**
     * @param movimientos  fecha de cada movimiento, en orden; una transferencia es uno solo
     * @param meses        desde el primer mes con movimientos hasta el actual, sin huecos
     * @param hitos        fecha de lo que se consigue al hacerlo una vez, por código de trofeo
     * @param categorias   desde cuándo se invierte en cada categoría con posición abierta, en orden
     * @param pagadoDeudas porcentaje pagado de todas las deudas a partir de cada fecha
     * @param huchasLlenas cuándo llegó cada hucha a su objetivo, en orden
     * @param guardados    los que ya tenía: no se pierden aunque se borren los datos
     * @param inicial      nivel con el que empezó, desde {@code inicialMes}
     */
    record Datos(LocalDate hoy, List<LocalDate> movimientos, NavigableMap<YearMonth, Mes> meses,
                 Map<String, LocalDate> hitos, List<LocalDate> categorias,
                 NavigableMap<LocalDate, Double> pagadoDeudas, List<LocalDate> huchasLlenas,
                 Map<String, Guardado> guardados, int inicial, YearMonth inicialMes) {
    }

    record Guardado(LocalDate fecha, LocalDate bajoDesde) {
    }

    record Resultado(Map<String, LocalDate> fechas, Map<String, Estado> estados, Map<PistaEnum, Double> actuales,
                     Map<PistaEnum, Integer> mesesFaltan, int xp, int nivel, int mejor, YearMonth mejorMes) {
    }

    private final Datos d;
    private final YearMonth actual;
    private final List<YearMonth> cerrados;
    private final Map<String, LocalDate> fechas = new HashMap<>();
    private final Map<String, Estado> estados = new HashMap<>();
    private final Map<PistaEnum, Double> actuales = new EnumMap<>(PistaEnum.class);
    private final Map<PistaEnum, Integer> mesesFaltan = new EnumMap<>(PistaEnum.class);
    /** Meses terminados en los que cada trofeo vivo estaba en pausa. */
    private final Map<String, Set<YearMonth>> pausas = new HashMap<>();

    private CalculoTrofeos(Datos d) {
        this.d = d;
        this.actual = YearMonth.from(d.hoy());
        this.cerrados = d.meses().keySet().stream().filter(m -> m.isBefore(actual)).toList();
    }

    static Resultado calcular(Datos datos) {
        return new CalculoTrofeos(datos).calcular();
    }

    private Resultado calcular() {
        PistaEnum.todos().filter(t -> t.objetivo() == null)
                .forEach(t -> apuntar(t, d.hitos().get(t.codigo())));
        contar(PistaEnum.MOVIMIENTOS, d.movimientos());
        contar(PistaEnum.HUCHAS, d.huchasLlenas());
        apuntados();
        mejorMes();
        deudas();
        viva(PistaEnum.TASA_AHORRO, VENTANA, this::tasa);
        viva(PistaEnum.MESES_AHORRANDO, 1, i -> (double) ventana(i).stream().filter(Mes::ahorra).count());
        viva(PistaEnum.COLCHON, MINIMO_PARA_COLCHON, this::colchon);
        viva(PistaEnum.INVERSIONES, VENTANA, this::parteInvertida);
        diversificacion();
        PistaEnum.todos().forEach(t -> estados.putIfAbsent(t.codigo(),
                fechas.containsKey(t.codigo()) ? Estado.CONSEGUIDO : Estado.SIN_CONSEGUIR));
        return rango();
    }

    // ── Para siempre ─────────────────────────────────────────────────────────

    /** Lo ya guardado manda si es anterior o si el historial ya no lo enseña. */
    private void apuntar(Trofeo t, LocalDate fecha) {
        Guardado antes = d.guardados().get(t.codigo());
        if (antes != null && (fecha == null || antes.fecha().isBefore(fecha))) {
            fecha = antes.fecha();
        }
        if (fecha != null) {
            fechas.put(t.codigo(), fecha);
        }
    }

    private static List<Trofeo> conObjetivo(PistaEnum pista) {
        return pista.trofeos().stream().filter(t -> t.objetivo() != null).toList();
    }

    /** El trofeo de N se consigue con lo que hace N en la lista. */
    private void contar(PistaEnum pista, List<LocalDate> cuando) {
        actuales.put(pista, (double) cuando.size());
        conObjetivo(pista).forEach(t ->
                apuntar(t, cuando.size() >= t.objetivo() ? cuando.get(t.objetivo() - 1) : null));
    }

    private void apuntados() {
        Map<Integer, LocalDate> primera = new HashMap<>();
        int seguidos = 0;
        for (YearMonth m : cerrados) {
            seguidos = d.meses().get(m).movimientos > 0 ? seguidos + 1 : 0;
            primera.putIfAbsent(seguidos, m.atEndOfMonth());
        }
        actuales.put(PistaEnum.APUNTADOS, (double) seguidos);
        conObjetivo(PistaEnum.APUNTADOS).forEach(t -> apuntar(t, primera.get(t.objetivo())));
    }

    private void mejorMes() {
        Double mejor = null;
        Map<Trofeo, LocalDate> cuando = new HashMap<>();
        for (YearMonth m : cerrados) {
            Mes mes = d.meses().get(m);
            if (mes.ingresos <= 0) {
                continue;
            }
            double parte = porcentaje(mes.ingresos - mes.gastos, mes.ingresos);
            mejor = mejor == null ? parte : Math.max(mejor, parte);
            conObjetivo(PistaEnum.AHORRO_MES).stream().filter(t -> parte + EPS >= t.objetivo())
                    .forEach(t -> cuando.putIfAbsent(t, m.atEndOfMonth()));
        }
        actuales.put(PistaEnum.AHORRO_MES, mejor);
        mesesFaltan.put(PistaEnum.AHORRO_MES, cerrados.isEmpty() ? 1 : 0);
        conObjetivo(PistaEnum.AHORRO_MES).forEach(t -> apuntar(t, cuando.get(t)));
    }

    private void deudas() {
        NavigableMap<LocalDate, Double> pagado = d.pagadoDeudas();
        actuales.put(PistaEnum.DEUDAS, pagado.isEmpty() ? null : pagado.lastEntry().getValue());
        conObjetivo(PistaEnum.DEUDAS).forEach(t -> apuntar(t, pagado.entrySet().stream()
                .filter(e -> e.getValue() + EPS >= t.objetivo()).map(Map.Entry::getKey).findFirst().orElse(null)));
    }

    // ── Vivos ────────────────────────────────────────────────────────────────

    private interface Valor {
        /** Con los meses terminados hasta el de la posición {@code i}, incluido. Null = no se sabe. */
        Double en(int i);
    }

    private void viva(PistaEnum pista, int mesesNecesarios, Valor valor) {
        List<Double> valores = new ArrayList<>();
        for (int i = 0; i < cerrados.size(); i++) {
            valores.add(i + 1 < mesesNecesarios ? null : valor.en(i));
        }
        actuales.put(pista, valores.isEmpty() ? null : valores.get(valores.size() - 1));
        mesesFaltan.put(pista, Math.max(0, mesesNecesarios - cerrados.size()));
        for (Trofeo t : conObjetivo(pista)) {
            LocalDate desde = null;
            int debajo = 0;
            Guardado antes = d.guardados().get(t.codigo());
            for (int i = 0; i < valores.size(); i++) {
                YearMonth mes = cerrados.get(i);
                Double v = valores.get(i);
                boolean llega = v != null && v + EPS >= t.objetivo();
                if (desde == null && antes != null && !mes.atEndOfMonth().isBefore(antes.fecha())) {
                    desde = antes.fecha();
                }
                if (llega) {
                    desde = desde == null ? mes.atEndOfMonth() : desde;
                    debajo = 0;
                } else if (desde != null && ++debajo >= 2) {
                    pausas.computeIfAbsent(t.codigo(), k -> new HashSet<>()).add(mes);
                }
            }
            apuntar(t, desde);
            if (fechas.containsKey(t.codigo())) {
                // Sin ningún mes que lo respalde (se borró el historial) tampoco suma.
                boolean nada = desde == null;
                estados.put(t.codigo(), nada || debajo >= 2 ? Estado.EN_PAUSA
                        : debajo == 1 ? Estado.EN_RIESGO : Estado.CONSEGUIDO);
            }
        }
    }

    private List<Mes> ventana(int i) {
        return cerrados.subList(Math.max(0, i + 1 - VENTANA), i + 1).stream().map(d.meses()::get).toList();
    }

    private Double tasa(int i) {
        double ingresos = ventana(i).stream().mapToDouble(m -> m.ingresos).sum();
        double gastos = ventana(i).stream().mapToDouble(m -> m.gastos).sum();
        return ingresos <= 0 ? null : porcentaje(ingresos - gastos, ingresos);
    }

    private Double parteInvertida(int i) {
        double ingresos = ventana(i).stream().mapToDouble(m -> m.ingresos).sum();
        double invertido = ventana(i).stream().mapToDouble(m -> m.invertido).sum();
        return ingresos <= 0 ? null : porcentaje(invertido, ingresos);
    }

    private Double colchon(int i) {
        double gasto = ventana(i).stream().mapToDouble(m -> m.gastos).average().orElse(0);
        return gasto <= 0 ? null : Math.max(0, d.meses().get(cerrados.get(i)).saldo) / gasto;
    }

    private static double porcentaje(double parte, double total) {
        return parte * 100 / total;
    }

    /** No hay historial de en qué se invertía, así que se mira lo de hoy y desde cuándo falta. */
    private void diversificacion() {
        int hoy = d.categorias().size();
        actuales.put(PistaEnum.DIVERSIFICACION, (double) hoy);
        for (Trofeo t : conObjetivo(PistaEnum.DIVERSIFICACION)) {
            boolean llega = hoy >= t.objetivo();
            apuntar(t, llega ? d.categorias().get(t.objetivo() - 1) : null);
            if (!llega && fechas.containsKey(t.codigo())) {
                LocalDate bajo = d.guardados().get(t.codigo()).bajoDesde();
                long cierres = bajo == null ? 0 : ChronoUnit.MONTHS.between(YearMonth.from(bajo), actual);
                estados.put(t.codigo(), cierres >= 2 ? Estado.EN_PAUSA : Estado.EN_RIESGO);
                if (cierres >= 2) {
                    pausas.computeIfAbsent(t.codigo(), k -> new HashSet<>()).add(actual.minusMonths(1));
                }
            }
        }
    }

    // ── Rango ────────────────────────────────────────────────────────────────

    private Resultado rango() {
        int nivel = 1;
        int mejor = 1;
        YearMonth mejorMes = d.inicialMes();
        YearMonth desde = fechas.values().stream().map(YearMonth::from).min(Comparator.naturalOrder())
                .filter(m -> m.isBefore(d.inicialMes())).orElse(d.inicialMes());
        for (YearMonth m = desde; !m.isAfter(actual); m = m.plusMonths(1)) {
            YearMonth mes = m;
            boolean cerrado = m.isBefore(actual);
            int xp = PistaEnum.todos().filter(t -> cuenta(t, mes, cerrado)).mapToInt(t -> t.metal().xp()).sum();
            // El mes en curso solo puede subir: bajar se decide al terminarlo.
            nivel = Math.max(RangoEnum.nivelDeXp(xp), cerrado ? nivel - 1 : nivel);
            if (m.equals(d.inicialMes())) {
                nivel = Math.max(nivel, d.inicial());
            }
            if (nivel > mejor) {
                mejor = nivel;
                mejorMes = m;
            }
        }
        int xp = PistaEnum.todos().filter(t -> suma(estados.get(t.codigo()))).mapToInt(t -> t.metal().xp()).sum();
        return new Resultado(fechas, estados, actuales, mesesFaltan, xp, nivel, mejor, mejorMes);
    }

    private boolean cuenta(Trofeo t, YearMonth mes, boolean cerrado) {
        LocalDate fecha = fechas.get(t.codigo());
        if (fecha == null || YearMonth.from(fecha).isAfter(mes)) {
            return false;
        }
        return cerrado ? !pausas.getOrDefault(t.codigo(), Set.of()).contains(mes) : suma(estados.get(t.codigo()));
    }

    private static boolean suma(Estado e) {
        return e == Estado.CONSEGUIDO || e == Estado.EN_RIESGO;
    }
}
