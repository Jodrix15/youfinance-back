package com.example.finanzas.service.impl;

import com.example.finanzas.dto.inversion.EvolucionRendimientoResponse;
import com.example.finanzas.dto.inversion.RendimientoResponse;
import com.example.finanzas.dto.inversion.RendimientoResponse.Periodo;
import com.example.finanzas.dto.inversion.RendimientoResponse.Total;
import com.example.finanzas.model.InversionFlujoEntity;
import com.example.finanzas.model.InversionOperacionEntity;
import com.example.finanzas.model.InversionValorEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.InversionFlujoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Cuánto han rendido las posiciones, día a día. Lo ganado un día es lo que cambió su
 * valor ({@link HistorialInversiones}), menos lo que entró o salió, más lo cobrado y
 * menos los gastos. El efectivo de las cuentas no cuenta.
 */
@Component
@RequiredArgsConstructor
public class RendimientoInversiones {

    private static final int DIAS_ANIO = 365;

    private final HistorialInversiones historial;
    private final InversionFlujoRepository flujoRepository;
    private final TransaccionRepository transaccionRepository;

    /** @param cuentas vacío = todas; 0 = las posiciones sin cuenta. */
    @Transactional(readOnly = true)
    public RendimientoResponse calcular(UserEntity user, Set<Long> cuentas, Integer anio) {
        List<Dia> dias = dias(user, cuentas);
        Map<YearMonth, List<Dia>> porMes = new TreeMap<>();
        Map<Integer, List<Dia>> porAnio = new TreeMap<>();
        for (Dia d : dias) {
            porMes.computeIfAbsent(YearMonth.from(d.fecha), k -> new ArrayList<>()).add(d);
            porAnio.computeIfAbsent(d.fecha.getYear(), k -> new ArrayList<>()).add(d);
        }
        return new RendimientoResponse(
                dias.isEmpty() ? null : dias.get(0).fecha,
                total(anio == null ? dias : porAnio.getOrDefault(anio, List.of())),
                porAnio.entrySet().stream().map(e -> periodo(e.getKey(), null, e.getValue())).toList(),
                porMes.entrySet().stream()
                        .map(e -> periodo(e.getKey().getYear(), e.getKey().getMonthValue(), e.getValue())).toList());
    }

    @Transactional(readOnly = true)
    public EvolucionRendimientoResponse evolucion(UserEntity user, Set<Long> cuentas, LocalDate inicio) {
        // El primer día es el punto de partida: lo ganado se cuenta desde el siguiente.
        List<Dia> dias = dias(user, cuentas).stream().filter(d -> !d.fecha.isBefore(inicio)).toList();
        List<LocalDate> fechas = new ArrayList<>();
        List<BigDecimal> valores = new ArrayList<>();
        BigDecimal ganado = BigDecimal.ZERO;
        double factor = 1;
        for (Dia d : dias) {
            if (!fechas.isEmpty()) {
                factor *= 1 + d.rentabilidad();
                ganado = ganado.add(d.ganado());
            }
            fechas.add(d.fecha);
            valores.add(porcentaje(factor - 1));
        }
        return new EvolucionRendimientoResponse(inicio, fechas, valores, ganado);
    }

    // ── Día a día ───────────────────────────────────────────────────────────

    /** Todo con signo menos los gastos, que son positivos. */
    private static final class Dia {
        final LocalDate fecha;
        BigDecimal antes = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        BigDecimal entra = BigDecimal.ZERO;
        BigDecimal sale = BigDecimal.ZERO;
        BigDecimal cobrado = BigDecimal.ZERO;
        BigDecimal vendido = BigDecimal.ZERO;
        BigDecimal comisiones = BigDecimal.ZERO;
        BigDecimal impuestos = BigDecimal.ZERO;

        Dia(LocalDate fecha) {
            this.fecha = fecha;
        }

        BigDecimal ganado() {
            return valor.subtract(antes).subtract(entra).add(sale).add(cobrado).subtract(gastos());
        }

        BigDecimal gastos() {
            return comisiones.add(impuestos);
        }

        /** Sobre lo que había más lo que entró ese día. Lo que sale ha estado invertido hasta entonces. */
        double rentabilidad() {
            double base = antes.add(entra).doubleValue();
            return base <= 0 ? 0 : Math.max(-1, ganado().doubleValue() / base);
        }

        /** Lo que vuelve al bolsillo ese día; negativo si se mete dinero. */
        double alBolsillo() {
            return sale.subtract(entra).add(cobrado).subtract(gastos()).doubleValue();
        }

        boolean vacio() {
            return valor.signum() == 0 && entra.signum() == 0 && sale.signum() == 0 && ganado().signum() == 0;
        }
    }

    /**
     * Desde el primer día con algo hasta hoy. Si de antes no se sabe todo, el primero
     * solo dice lo que valían las posiciones al empezar a contar.
     */
    private List<Dia> dias(UserEntity user, Set<Long> cuentas) {
        LocalDate hoy = LocalDate.now();
        LocalDate partida = user.getRendimientoDesde();
        List<List<InversionValorEntity>> valores = historial.porCuenta(user).entrySet().stream()
                .filter(e -> cuentas.isEmpty() || cuentas.contains(e.getKey()))
                .map(Map.Entry::getValue).toList();

        TreeMap<LocalDate, Dia> apuntado = new TreeMap<>();
        for (InversionFlujoEntity f : flujoRepository.deUsuario(user.getId())) {
            if (cuentas.isEmpty() || cuentas.contains(HistorialInversiones.clave(f.getCuenta()))) {
                sumar(apuntado.computeIfAbsent(f.getFecha(), Dia::new), f);
            }
        }
        for (Object[] fila : transaccionRepository.ingresosDeInversionPorCuentaYDia(user.getId())) {
            if (cuentas.isEmpty() || cuentas.contains(((Number) fila[0]).longValue())) {
                Dia d = apuntado.computeIfAbsent((LocalDate) fila[1], Dia::new);
                d.cobrado = d.cobrado.add(new BigDecimal(fila[2].toString()));
            }
        }

        LocalDate desde = partida;
        if (desde == null) {
            desde = valores.stream().map(l -> l.get(0).getFecha()).min(LocalDate::compareTo).orElse(null);
            if (!apuntado.isEmpty() && (desde == null || apuntado.firstKey().isBefore(desde))) {
                desde = apuntado.firstKey();
            }
        }
        List<Dia> dias = new ArrayList<>();
        BigDecimal antes = BigDecimal.ZERO;
        for (LocalDate f = desde; f != null && !f.isAfter(hoy); f = f.plusDays(1)) {
            Dia d = f.equals(partida) ? new Dia(f) : apuntado.getOrDefault(f, new Dia(f));
            for (List<InversionValorEntity> filas : valores) {
                InversionValorEntity vigente = HistorialInversiones.vigente(filas, f);
                d.valor = d.valor.add(vigente == null ? BigDecimal.ZERO : vigente.getValor());
            }
            d.antes = f.equals(partida) ? d.valor : antes;
            antes = d.valor;
            if (!dias.isEmpty() || !d.vacio()) {
                dias.add(d);
            }
        }
        return dias;
    }

    private static void sumar(Dia d, InversionFlujoEntity f) {
        if (f.getImporte().signum() >= 0) {
            d.entra = d.entra.add(f.getImporte());
        } else {
            d.sale = d.sale.subtract(f.getImporte());
        }
        InversionOperacionEntity o = f.getOperacion();
        if (o == null) {
            return;
        }
        d.comisiones = d.comisiones.add(oCero(o.getComision()));
        d.impuestos = d.impuestos.add(oCero(o.getImpuestos()));
        if (o.getAportadoBaja() != null) {
            d.vendido = d.vendido.add(o.getImporte().subtract(o.getAportadoBaja()));
        }
    }

    // ── Sumas ───────────────────────────────────────────────────────────────

    private static Periodo periodo(int anio, Integer mes, List<Dia> dias) {
        BigDecimal ganado = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        for (Dia d : dias) {
            ganado = ganado.add(d.ganado());
            gastos = gastos.subtract(d.gastos());
        }
        return new Periodo(anio, mes, porcentaje(acumulada(dias)), ganado, gastos);
    }

    private static Total total(List<Dia> dias) {
        BigDecimal ganado = BigDecimal.ZERO;
        BigDecimal cobrado = BigDecimal.ZERO;
        BigDecimal vendido = BigDecimal.ZERO;
        BigDecimal comisiones = BigDecimal.ZERO;
        BigDecimal impuestos = BigDecimal.ZERO;
        for (Dia d : dias) {
            ganado = ganado.add(d.ganado());
            cobrado = cobrado.add(d.cobrado);
            vendido = vendido.add(d.vendido);
            comisiones = comisiones.subtract(d.comisiones);
            impuestos = impuestos.subtract(d.impuestos);
        }
        BigDecimal valor = ganado.subtract(cobrado).subtract(vendido).subtract(comisiones).subtract(impuestos);
        Double inversiones = acumulada(dias);
        Double dinero = tir(dias);
        long cuantos = dias.isEmpty() ? 0 : ChronoUnit.DAYS.between(dias.get(0).fecha, dias.get(dias.size() - 1).fecha);
        return new Total(ganado, valor, cobrado, vendido, comisiones, impuestos,
                porcentaje(inversiones), alAnio(inversiones, cuantos), porcentaje(dinero), alAnio(dinero, cuantos));
    }

    /** Encadena la rentabilidad de cada día; null si nunca hubo nada invertido. */
    private static Double acumulada(List<Dia> dias) {
        if (dias.stream().allMatch(d -> d.antes.add(d.entra).signum() <= 0)) {
            return null;
        }
        double factor = 1;
        for (Dia d : dias) {
            factor *= 1 + d.rentabilidad();
        }
        return factor - 1;
    }

    /**
     * El tanto que, aplicado a cada aportación durante el tiempo que ha estado, da lo que
     * hay al final. De todo el periodo, no al año: en pocos días, al año no dice nada.
     */
    private static Double tir(List<Dia> dias) {
        if (dias.size() < 2) {
            return null;
        }
        Dia ultimo = dias.get(dias.size() - 1);
        double periodo = dias.size() - 1;
        double[] pagos = new double[dias.size()];
        for (int i = 0; i < pagos.length; i++) {
            pagos[i] = dias.get(i).alBolsillo();
        }
        pagos[0] -= dias.get(0).antes.doubleValue();
        pagos[pagos.length - 1] += ultimo.valor.doubleValue();

        double bajo = -0.9999;
        double alto = 1000;
        double enBajo = saldo(pagos, bajo, periodo);
        if (enBajo * saldo(pagos, alto, periodo) >= 0) {
            return null;
        }
        for (int i = 0; i < 100; i++) {
            double medio = (bajo + alto) / 2;
            double enMedio = saldo(pagos, medio, periodo);
            if (enMedio * enBajo > 0) {
                bajo = medio;
            } else {
                alto = medio;
            }
        }
        return (bajo + alto) / 2;
    }

    private static double saldo(double[] pagos, double tanto, double periodo) {
        double suma = 0;
        for (int i = 0; i < pagos.length; i++) {
            if (pagos[i] != 0) {
                suma += pagos[i] * Math.pow(1 + tanto, (periodo - i) / periodo);
            }
        }
        return suma;
    }

    private static BigDecimal alAnio(Double tanto, long dias) {
        return tanto == null || dias < DIAS_ANIO ? null
                : porcentaje(Math.pow(1 + tanto, (double) DIAS_ANIO / dias) - 1);
    }

    private static BigDecimal porcentaje(Double tanto) {
        return tanto == null ? null : BigDecimal.valueOf(tanto * 100).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal oCero(BigDecimal n) {
        return n == null ? BigDecimal.ZERO : n;
    }
}
