package com.example.finanzas.service.impl;

import com.example.finanzas.dto.importacion.MovimientoLeidoResponse.Pareja;
import com.example.finanzas.dto.importacion.MovimientoLeidoResponse.Recordada;
import com.example.finanzas.model.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lo que ayuda a reconocer una transferencia entre dos cuentas al importar: la otra mitad, si ya
 * está apuntada en otra cuenta, y los textos que el usuario ha pedido recordar. Solo propone: elige el usuario.
 * Las que están en dos archivos sin importar las empareja el front, que los tiene los dos delante.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class TransferenciasAlImportar {

    private static final int MAX_PAREJAS = 3;

    /**
     * Gastos e ingresos que pueden ser en realidad media transferencia. Los que pagan un recurrente, salen
     * de una hucha, son de una posición o están en Me deben ya tienen un sentido que se perdería al cambiarlos.
     */
    private static final String APUNTADOS = """
            select t.id movimiento_id, t.cuenta_id, t.fecha_transaccion fecha, t.importe, t.descripcion, c.nombre categoria
            from transaccion t join cuenta cu on cu.id = t.cuenta_id left join categoria c on c.id = t.categoria_id
            where cu.user_id = ? and cu.id <> ? and cu.cerrada_el is null
              and t.tipo_movimiento in ('GASTO', 'INGRESO') and t.hucha_id is null and t.inversion_id is null
              and not exists (select 1 from recurrente_pago p where p.transaccion_id = t.id)
              and not exists (select 1 from prestamo d where d.transaccion_id = t.id)
              and not exists (select 1 from prestamo_cobro d where d.transaccion_id = t.id)
              and t.fecha_transaccion between ? and ?""";

    private static final RowMapper<Candidata> CANDIDATA = (r, n) -> new Candidata(
            new Pareja(r.getLong("cuenta_id"), r.getLong("movimiento_id"),
                    r.getObject("fecha", LocalDate.class), r.getString("descripcion"), r.getString("categoria")),
            r.getBigDecimal("importe"));

    private record Candidata(Pareja pareja, BigDecimal importe) {

        boolean encaja(LocalDate fecha, BigDecimal otro) {
            return importe.negate().compareTo(otro) == 0 && dias(fecha) <= ImportacionServiceImpl.DIAS_MARGEN;
        }

        long dias(LocalDate fecha) {
            return Math.abs(ChronoUnit.DAYS.between(pareja.fecha(), fecha));
        }
    }

    private final JdbcTemplate jdbc;

    // ── La otra mitad ────────────────────────────────────────────────────────

    /** Por número de línea: mismo importe con el signo contrario en otra cuenta, con pocos días de diferencia. */
    Map<Integer, List<Pareja>> parejas(Long cuentaId, List<LectorCsv.Movimiento> lineas, UserEntity user) {
        if (lineas.isEmpty()) {
            return Map.of();
        }
        LocalDate desde = primera(lineas).minusDays(ImportacionServiceImpl.DIAS_MARGEN);
        LocalDate hasta = ultima(lineas).plusDays(ImportacionServiceImpl.DIAS_MARGEN);
        List<Candidata> candidatas = jdbc.query(APUNTADOS, CANDIDATA, user.getId().toString(), cuentaId, desde, hasta);
        Map<Integer, List<Pareja>> parejas = new HashMap<>();
        for (LectorCsv.Movimiento m : lineas) {
            List<Pareja> suyas = candidatas.stream()
                    .filter(c -> c.encaja(m.fecha(), m.importe()))
                    .sorted(Comparator.comparingLong(c -> c.dias(m.fecha())))
                    .limit(MAX_PAREJAS).map(Candidata::pareja).toList();
            if (!suyas.isEmpty()) {
                parejas.put(m.linea(), suyas);
            }
        }
        return parejas;
    }

    /** El movimiento que va a pasar a ser transferencia sigue siendo la otra mitad de esta línea. */
    void exigirPareja(Long movimientoId, Long cuentaId, Long otraCuentaId, LocalDate fecha, BigDecimal importe, UserEntity user) {
        boolean vale = otraCuentaId != null && jdbc.query(APUNTADOS + " and t.id = ?", CANDIDATA,
                        user.getId().toString(), cuentaId, fecha.minusDays(ImportacionServiceImpl.DIAS_MARGEN),
                        fecha.plusDays(ImportacionServiceImpl.DIAS_MARGEN), movimientoId).stream()
                .anyMatch(c -> c.pareja().cuentaId().equals(otraCuentaId) && c.encaja(fecha, importe));
        if (!vale) {
            throw new IllegalArgumentException(
                    "El movimiento de la otra cuenta ha cambiado o ya no existe. Vuelve a subir el archivo.");
        }
    }

    private static LocalDate primera(List<LectorCsv.Movimiento> lineas) {
        return lineas.stream().map(LectorCsv.Movimiento::fecha).min(Comparator.naturalOrder()).orElseThrow();
    }

    private static LocalDate ultima(List<LectorCsv.Movimiento> lineas) {
        return lineas.stream().map(LectorCsv.Movimiento::fecha).max(Comparator.naturalOrder()).orElseThrow();
    }

    // ── Recordadas ───────────────────────────────────────────────────────────

    /** Por texto ya normalizado. */
    Map<String, Recordada> recordadas(Long cuentaId) {
        Map<String, Recordada> recordadas = new HashMap<>();
        jdbc.query("""
                select r.id, r.texto, r.otra_cuenta_id from transferencia_recordada r
                join cuenta cu on cu.id = r.otra_cuenta_id
                where r.cuenta_id = ? and cu.cerrada_el is null""", r -> {
            recordadas.put(r.getString("texto"), new Recordada(r.getLong("id"), r.getLong("otra_cuenta_id")));
        }, cuentaId);
        return recordadas;
    }

    void recordar(Long cuentaId, String descripcion, Long otraCuentaId) {
        jdbc.update("insert into transferencia_recordada (cuenta_id, texto, otra_cuenta_id) values (?, ?, ?) "
                + "on duplicate key update otra_cuenta_id = ?", cuentaId, clave(descripcion), otraCuentaId, otraCuentaId);
    }

    void olvidar(Long cuentaId, Long id) {
        jdbc.update("delete from transferencia_recordada where id = ? and cuenta_id = ?", id, cuentaId);
    }

    /** Igual que en el front: sin acentos, mayúsculas ni espacios de más. */
    static String clave(String descripcion) {
        return descripcion == null ? "" : Normalizer.normalize(descripcion, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }
}
