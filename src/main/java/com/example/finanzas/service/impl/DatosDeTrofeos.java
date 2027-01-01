package com.example.finanzas.service.impl;

import com.example.finanzas.model.DeudaEntity;
import com.example.finanzas.model.RangoUsuarioEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoCambioDeudaEnum;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.model.trofeo.RangoEnum;
import com.example.finanzas.repository.DeudaCambioRepository;
import com.example.finanzas.repository.DeudaRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.impl.CalculoTrofeos.Datos;
import com.example.finanzas.service.impl.CalculoTrofeos.Guardado;
import com.example.finanzas.service.impl.CalculoTrofeos.Mes;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/** Reúne del historial lo que necesita {@link CalculoTrofeos}. Solo lee. */
@Component
@RequiredArgsConstructor
class DatosDeTrofeos {

    private final TransaccionRepository transacciones;
    private final DeudaRepository deudas;
    private final DeudaCambioRepository cambiosDeDeuda;
    private final JdbcTemplate jdbc;

    Datos reunir(UserEntity user, Map<String, Guardado> guardados, RangoUsuarioEntity rango, LocalDate hoy) {
        String id = user.getId().toString();
        List<LocalDate> movimientos = new ArrayList<>();
        NavigableMap<YearMonth, Mes> meses = meses(user, hoy, movimientos);
        Map<String, LocalDate> logros = logros(id);
        int inicial = rango != null ? rango.getInicial() : RangoEnum.nivelDeLogros(logros.size());
        YearMonth inicialMes = YearMonth.from(rango != null ? rango.getInicialMes() : hoy);
        return new Datos(hoy, movimientos, meses, hitos(id, hoy, logros, movimientos),
                categorias(id, hoy), pagado(user, hoy), huchasLlenas(id, hoy), guardados, inicial, inicialMes);
    }

    private NavigableMap<YearMonth, Mes> meses(UserEntity user, LocalDate hoy, List<LocalDate> movimientos) {
        NavigableMap<YearMonth, Mes> meses = new TreeMap<>();
        Set<String> transferencias = new HashSet<>();
        for (Object[] f : transacciones.paraTrofeos(user.getId(), hoy)) {
            LocalDate fecha = (LocalDate) f[0];
            TipoMovimientoEnum tipo = (TipoMovimientoEnum) f[1];
            double importe = ((BigDecimal) f[3]).doubleValue();
            boolean corriente = f[5] == TipoCuentaEnum.CORRIENTE;
            Mes mes = meses.computeIfAbsent(YearMonth.from(fecha), m -> new Mes());
            if (f[4] == null || transferencias.add((String) f[4])) {
                movimientos.add(fecha);
                mes.movimientos++;
            }
            if (tipo == TipoMovimientoEnum.INGRESO) {
                mes.ingresos += decimal(f[2]);
            } else if (tipo == TipoMovimientoEnum.GASTO) {
                mes.gastos -= decimal(f[2]);
            } else if (corriente && (tipo == TipoMovimientoEnum.INVERSION || f[7] == TipoCuentaEnum.INVERSION)) {
                // Sale de una cuenta corriente hacia las inversiones, o vuelve.
                mes.invertido -= importe;
            }
            if (corriente && !(Boolean) f[6]) {
                mes.saldo += importe;
            }
        }
        if (meses.isEmpty()) {
            return meses;
        }
        double saldo = jdbc.queryForObject("""
                select coalesce(sum(saldo_inicial), 0) from cuenta
                where user_id = ? and tipo = 'CORRIENTE' and excluida = 0""", Double.class, user.getId().toString());
        for (YearMonth m = meses.firstKey(); !m.isAfter(YearMonth.from(hoy)); m = m.plusMonths(1)) {
            Mes mes = meses.computeIfAbsent(m, k -> new Mes());
            saldo += mes.saldo;
            mes.saldo = saldo;
        }
        return meses;
    }

    private static double decimal(Object o) {
        return o == null ? 0 : new BigDecimal(o.toString()).doubleValue();
    }

    private Map<String, LocalDate> logros(String id) {
        Map<String, LocalDate> logros = new HashMap<>();
        jdbc.query("select codigo, date(fecha_desbloqueo) dia from logro_usuario where user_id = ?",
                r -> { logros.put(r.getString("codigo"), r.getObject("dia", LocalDate.class)); }, id);
        return logros;
    }

    /** De lo que no guarda su fecha vale el día del logro antiguo o, si no lo hay, hoy. */
    private Map<String, LocalDate> hitos(String id, LocalDate hoy, Map<String, LocalDate> logros,
                                         List<LocalDate> movimientos) {
        Map<String, LocalDate> hitos = new HashMap<>();
        if (hay("cuenta", id)) {
            hitos.put("PASOS_CUENTA", primera(hoy, logros.get("PRIMERA_CUENTA"),
                    movimientos.isEmpty() ? null : movimientos.get(0)));
        }
        if (hay("gasto_recurrente", id)) {
            hitos.put("PASOS_RECURRENTE", hoy);
        }
        if (hay("presupuesto", id)) {
            hitos.put("PASOS_PRESUPUESTO", primera(hoy, logros.get("PRESUPUESTADO"),
                    fecha("select min(fecha_creacion) from presupuesto where user_id = ?", id)));
        }
        if (hay("inversion", id) || hay("inversion_operacion", id)) {
            hitos.put("INVERSIONES_PRIMERA", primera(hoy, logros.get("PRIMERA_INVERSION"),
                    fecha("select min(fecha) from inversion_operacion where user_id = ?", id),
                    fecha("select min(fecha) from inversion_valor where user_id = ? and valor > 0", id)));
        }
        if (hay("hucha", id)) {
            hitos.put("HUCHAS_PRIMERA", primera(hoy, fecha("""
                    select min(m.fecha) from hucha_movimiento m join hucha h on h.id = m.hucha_id
                    where h.user_id = ?""", id)));
        }
        return hitos;
    }

    private boolean hay(String tabla, String id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from " + tabla + " where user_id = ?)", Boolean.class, id));
    }

    private LocalDate fecha(String sql, String id) {
        return jdbc.queryForObject(sql, LocalDate.class, id);
    }

    private static LocalDate primera(LocalDate hoy, LocalDate... fechas) {
        return Arrays.stream(fechas).filter(Objects::nonNull).reduce(hoy, (a, b) -> b.isBefore(a) ? b : a);
    }

    /** Desde cuándo hay algo en cada categoría con posición abierta: su primera compra apuntada o, sin ella, hoy. */
    private List<LocalDate> categorias(String id, LocalDate hoy) {
        return jdbc.query("""
                select min(coalesce((select min(o.fecha) from inversion_operacion o where o.inversion_id = i.id), ?)) dia
                from inversion i where i.user_id = ? group by i.categoria_id order by dia""",
                (r, n) -> primera(hoy, r.getObject("dia", LocalDate.class)), hoy, id);
    }

    /**
     * Qué parte de las deudas de ahora estaba pagada cada día: lo pagado hoy menos lo que se pagó
     * después. Lo de antes de que hubiera historial cuenta desde el día en que empieza.
     */
    private NavigableMap<LocalDate, Double> pagado(UserEntity user, LocalDate hoy) {
        List<DeudaEntity> todas = deudas.findByUserId(user.getId()).stream()
                .filter(x -> x.getImporteTotal().signum() > 0).toList();
        NavigableMap<LocalDate, Double> pagado = new TreeMap<>();
        if (todas.isEmpty()) {
            return pagado;
        }
        double total = todas.stream().mapToDouble(x -> x.getImporteTotal().doubleValue()).sum();
        double ahora = todas.stream().mapToDouble(x -> Math.min(x.getImporteTotal().doubleValue(),
                x.getCantidadPagada() == null ? 0 : x.getCantidadPagada().doubleValue())).sum();
        NavigableMap<LocalDate, Double> pagos = new TreeMap<>();
        cambiosDeDeuda.findByUserId(user.getId()).stream()
                .filter(c -> c.getTipo() == TipoCambioDeudaEnum.PAGO && !c.getFechaReal().isAfter(hoy))
                .forEach(c -> pagos.merge(c.getFechaReal(), -c.getImporte().doubleValue(), Double::sum));
        double acumulado = ahora - pagos.values().stream().mapToDouble(Double::doubleValue).sum();
        LocalDate inicio = todas.stream().map(DeudaEntity::getHistorialDesde).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).filter(f -> f.isBefore(hoy)).orElse(hoy);
        pagado.put(pagos.isEmpty() || inicio.isBefore(pagos.firstKey()) ? inicio : pagos.firstKey().minusDays(1),
                Math.max(0, acumulado) * 100 / total);
        for (Map.Entry<LocalDate, Double> p : pagos.entrySet()) {
            acumulado += p.getValue();
            pagado.put(p.getKey(), Math.max(0, acumulado) * 100 / total);
        }
        return pagado;
    }

    /** El primer día en que cada hucha con objetivo lo alcanzó, también si después se gastó o se archivó. */
    private List<LocalDate> huchasLlenas(String id, LocalDate hoy) {
        Map<Long, BigDecimal> metas = new HashMap<>();
        Map<Long, BigDecimal> hay = new HashMap<>();
        jdbc.query("""
                select h.id, h.meta, case when h.toda_la_cuenta then c.saldo_inicial else 0 end inicial
                from hucha h join cuenta c on c.id = h.cuenta_id where h.user_id = ? and h.meta > 0""", r -> {
            metas.put(r.getLong("id"), r.getBigDecimal("meta"));
            hay.put(r.getLong("id"), r.getBigDecimal("inicial"));
        }, id);
        Map<Long, LocalDate> llenas = new HashMap<>();
        hay.forEach((h, b) -> {
            if (b.compareTo(metas.get(h)) >= 0) {
                llenas.put(h, hoy);
            }
        });
        // A igual día, primero lo que entra: un gasto el mismo día no esconde que se llegó.
        jdbc.query("""
                select hucha, fecha, importe from (
                  select m.hucha_id hucha, m.fecha, m.importe from hucha_movimiento m join hucha h on h.id = m.hucha_id
                  where h.user_id = ? and h.toda_la_cuenta = 0
                  union all
                  select t.hucha_id, t.fecha_transaccion, t.importe from transaccion t join hucha h on h.id = t.hucha_id
                  where h.user_id = ? and h.toda_la_cuenta = 0
                  union all
                  select h.id, t.fecha_transaccion, t.importe from transaccion t join hucha h on h.cuenta_id = t.cuenta_id
                  where h.user_id = ? and h.toda_la_cuenta = 1) x
                where fecha <= ? order by fecha, importe desc""", r -> {
            long hucha = r.getLong("hucha");
            if (metas.containsKey(hucha)
                    && hay.merge(hucha, r.getBigDecimal("importe"), BigDecimal::add).compareTo(metas.get(hucha)) >= 0) {
                llenas.putIfAbsent(hucha, r.getObject("fecha", LocalDate.class));
            }
        }, id, id, id, hoy);
        return llenas.values().stream().sorted().toList();
    }
}
