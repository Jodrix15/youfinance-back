package com.example.finanzas.service.impl;

import com.example.finanzas.dto.trofeo.TrofeosResponse.Estado;
import com.example.finanzas.model.trofeo.PistaEnum;
import com.example.finanzas.model.trofeo.RangoEnum;
import com.example.finanzas.model.trofeo.Trofeo;
import com.example.finanzas.service.impl.CalculoTrofeos.Datos;
import com.example.finanzas.service.impl.CalculoTrofeos.Guardado;
import com.example.finanzas.service.impl.CalculoTrofeos.Mes;
import com.example.finanzas.service.impl.CalculoTrofeos.Resultado;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class CalculoTrofeosTest {

    private static final YearMonth ENERO = YearMonth.of(2025, 1);

    private final NavigableMap<YearMonth, Mes> meses = new TreeMap<>();
    private final List<LocalDate> movimientos = new ArrayList<>();
    private final Map<String, LocalDate> hitos = new HashMap<>();
    private final Map<String, Guardado> guardados = new HashMap<>();
    private List<LocalDate> categorias = List.of();
    private int inicial = 1;
    private YearMonth inicialMes;

    /** Añade un mes al final. */
    private CalculoTrofeosTest mes(double ingresos, double gastos, double invertido, double saldo) {
        YearMonth m = meses.isEmpty() ? ENERO : meses.lastKey().plusMonths(1);
        Mes mes = new Mes();
        mes.ingresos = ingresos;
        mes.gastos = gastos;
        mes.invertido = invertido;
        mes.saldo = saldo;
        mes.movimientos = 1;
        movimientos.add(m.atDay(1));
        meses.put(m, mes);
        return this;
    }

    private CalculoTrofeosTest meses(int cuantos, double ingresos, double gastos) {
        for (int i = 0; i < cuantos; i++) {
            mes(ingresos, gastos, 0, 0);
        }
        return this;
    }

    /** Con todos los meses añadidos ya terminados y el siguiente recién empezado. */
    private Resultado alTerminar() {
        return en(meses.lastKey().plusMonths(1).atDay(1));
    }

    private Resultado en(LocalDate hoy) {
        return CalculoTrofeos.calcular(new Datos(hoy, movimientos, meses, hitos, categorias, new TreeMap<>(),
                List.of(), guardados, inicial, inicialMes == null ? YearMonth.from(hoy) : inicialMes));
    }

    @Test
    void sonCuarentaYCuatroYNingunCodigoSeRepite() {
        List<String> codigos = PistaEnum.todos().map(Trofeo::codigo).toList();
        assertThat(codigos).hasSize(44).doesNotHaveDuplicates().allMatch(c -> c.length() <= 40);
    }

    @Test
    void elRangoMasAltoSeAlcanzaSinDeudasNiInversiones() {
        int xp = PistaEnum.todos().filter(t -> !t.codigo().startsWith("DEUDAS") && !t.codigo().startsWith("INVERSIONES")
                && !t.codigo().startsWith("DIVERSIFICACION")).mapToInt(t -> t.metal().xp()).sum();
        assertThat(RangoEnum.nivelDeXp(xp)).isEqualTo(10);
    }

    @Test
    void sinHistorialNoHayNadaYElRangoEsElPrimero() {
        Resultado r = en(LocalDate.of(2025, 5, 3));
        assertThat(r.fechas()).isEmpty();
        assertThat(r.estados().values()).containsOnly(Estado.SIN_CONSEGUIR);
        assertThat(r.nivel()).isEqualTo(1);
        assertThat(r.actuales().get(PistaEnum.COLCHON)).isNull();
    }

    @Test
    void elMesSinTerminarNoCuenta() {
        meses(1, 1000, 500);
        assertThat(en(LocalDate.of(2025, 1, 31)).fechas()).doesNotContainKey("AHORRO_MES_40");
        assertThat(en(LocalDate.of(2025, 2, 1)).fechas()).containsEntry("AHORRO_MES_40", LocalDate.of(2025, 1, 31));
    }

    @Test
    void unMesSinIngresosNoDaPorcentajeDeAhorro() {
        meses(1, 0, 500);
        assertThat(alTerminar().actuales().get(PistaEnum.AHORRO_MES)).isNull();
    }

    @Test
    void laTasaDeUnAnoEsperaADoceMesesTerminados() {
        meses(11, 1000, 800);
        Resultado r = alTerminar();
        assertThat(r.actuales().get(PistaEnum.TASA_AHORRO)).isNull();
        assertThat(r.mesesFaltan().get(PistaEnum.TASA_AHORRO)).isEqualTo(1);
        meses(1, 1000, 800);
        r = alTerminar();
        assertThat(r.actuales().get(PistaEnum.TASA_AHORRO)).isEqualTo(20);
        assertThat(r.fechas()).containsEntry("TASA_AHORRO_20", LocalDate.of(2025, 12, 31));
    }

    @Test
    void unMesPorDebajoAvisaYDosDejanEnPausaHastaQueSeRecupera() {
        meses(3, 1000, 900);
        meses.values().forEach(m -> m.saldo = 2700);
        assertThat(alTerminar().estados()).containsEntry("COLCHON_3", Estado.CONSEGUIDO);

        mes(1000, 900, 0, 100);
        Resultado r = alTerminar();
        assertThat(r.estados()).containsEntry("COLCHON_3", Estado.EN_RIESGO);
        int conMargen = r.xp();

        mes(1000, 900, 0, 100);
        r = alTerminar();
        assertThat(r.estados()).containsEntry("COLCHON_3", Estado.EN_PAUSA);
        assertThat(r.fechas()).containsEntry("COLCHON_3", LocalDate.of(2025, 3, 31));
        assertThat(r.xp()).isLessThan(conMargen);

        mes(1000, 900, 0, 2700);
        r = alTerminar();
        assertThat(r.estados()).containsEntry("COLCHON_3", Estado.CONSEGUIDO);
        assertThat(r.fechas()).containsEntry("COLCHON_3", LocalDate.of(2025, 3, 31));
    }

    @Test
    void dosMesesSueltosPorDebajoNoDejanEnPausa() {
        for (double saldo : new double[]{2700, 2700, 2700, 0, 2700, 0}) {
            mes(1000, 900, 0, saldo);
        }
        assertThat(alTerminar().estados()).containsEntry("COLCHON_3", Estado.EN_RIESGO);
    }

    @Test
    void loInvertidoVaPorLoIngresadoYLoRetiradoResta() {
        for (int i = 0; i < 12; i++) {
            mes(1000, 500, i == 11 ? -100 : 100, 0);
        }
        // 1.100 metidos menos 100 sacados, de 12.000.
        assertThat(alTerminar().actuales().get(PistaEnum.INVERSIONES)).isCloseTo(1000 * 100 / 12000d,
                org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    void losMesesApuntadosSeCuentanSeguidos() {
        meses(2, 100, 0);
        mes(0, 0, 0, 0);
        meses.lastEntry().getValue().movimientos = 0;
        meses(2, 100, 0);
        assertThat(alTerminar().fechas()).doesNotContainKey("APUNTADOS_3");
        meses(1, 100, 0);
        assertThat(alTerminar().fechas()).containsEntry("APUNTADOS_3", LocalDate.of(2025, 6, 30));
    }

    @Test
    void elRangoBajaComoMuchoUnNivelPorMesYGuardaElMejor() {
        for (int i = 0; i < 24; i++) {
            mes(2000, 1000, 400, 12000);
        }
        Resultado bien = alTerminar();
        int puntos = RangoEnum.nivelDeXp(bien.xp());
        assertThat(bien.nivel()).isEqualTo(puntos);

        int nivel = bien.nivel();
        for (int i = 0; i < 12; i++) {
            mes(500, 2000, 0, 0);
            Resultado r = alTerminar();
            assertThat(r.nivel()).isBetween(nivel - 1, nivel);
            assertThat(r.nivel()).isGreaterThanOrEqualTo(RangoEnum.nivelDeXp(r.xp()));
            assertThat(r.mejor()).isEqualTo(bien.nivel());
            nivel = r.nivel();
        }
        assertThat(nivel).isLessThan(bien.nivel());
    }

    @Test
    void nadieEmpiezaPorDebajoDelRangoQueYaTenia() {
        inicial = 6;
        meses(2, 1000, 1000);
        LocalDate estreno = LocalDate.of(2025, 3, 10);
        assertThat(en(estreno).nivel()).isEqualTo(6);
        inicialMes = YearMonth.from(estreno);
        meses(1, 1000, 1000);
        // Después baja poco a poco, como cualquier otro.
        assertThat(alTerminar().nivel()).isBetween(5, 6);
        meses(1, 1000, 1000);
        assertThat(alTerminar().nivel()).isLessThan(6);
        assertThat(alTerminar().mejor()).isEqualTo(6);
    }

    @Test
    void loConseguidoNoSePierdeSiSeBorraElHistorial() {
        guardados.put("MOVIMIENTOS_100", new Guardado(LocalDate.of(2024, 5, 1), null));
        guardados.put("COLCHON_3", new Guardado(LocalDate.of(2024, 5, 31), null));
        Resultado r = en(LocalDate.of(2025, 5, 3));
        assertThat(r.fechas()).containsEntry("MOVIMIENTOS_100", LocalDate.of(2024, 5, 1));
        assertThat(r.estados()).containsEntry("MOVIMIENTOS_100", Estado.CONSEGUIDO)
                .containsEntry("COLCHON_3", Estado.EN_PAUSA);
    }

    @Test
    void laDiversificacionTambienTieneUnMesDeMargen() {
        categorias = List.of(LocalDate.of(2025, 1, 5), LocalDate.of(2025, 2, 5), LocalDate.of(2025, 3, 5));
        assertThat(en(LocalDate.of(2025, 4, 1)).fechas()).containsEntry("DIVERSIFICACION_3", LocalDate.of(2025, 3, 5));
        categorias = categorias.subList(0, 2);
        guardados.put("DIVERSIFICACION_3", new Guardado(LocalDate.of(2025, 3, 5), LocalDate.of(2025, 4, 20)));
        assertThat(en(LocalDate.of(2025, 5, 31)).estados()).containsEntry("DIVERSIFICACION_3", Estado.EN_RIESGO);
        assertThat(en(LocalDate.of(2025, 6, 1)).estados()).containsEntry("DIVERSIFICACION_3", Estado.EN_PAUSA);
    }
}
