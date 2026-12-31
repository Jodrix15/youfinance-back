package com.example.finanzas.repository;

import com.example.finanzas.dto.movimiento.FiltroMovimientos;
import com.example.finanzas.model.TransaccionEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
class BusquedaMovimientosImpl implements BusquedaMovimientos {

    /**
     * El join con categoría es LEFT: las transferencias no tienen categoría y un
     * inner join implícito las dejaría fuera del listado.
     */
    private static final String DESDE = " from TransaccionEntity t left join t.categoria c where ";

    private final EntityManager em;

    @Override
    public Page<TransaccionEntity> buscar(UUID userId, FiltroMovimientos filtro, Pageable pageable) {
        Condiciones donde = new Condiciones(userId, filtro);
        // Los campos del orden los limita el service: aquí llegan ya comprobados.
        String orden = pageable.getSort().stream()
                .map(o -> (o.getProperty().startsWith("c.") ? "" : "t.") + o.getProperty() + " " + o.getDirection())
                .collect(Collectors.joining(", "));
        TypedQuery<TransaccionEntity> pagina = em.createQuery(
                "select t" + DESDE + donde + (orden.isEmpty() ? "" : " order by " + orden), TransaccionEntity.class);
        donde.valores.forEach(pagina::setParameter);
        List<TransaccionEntity> filas = pagina
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        TypedQuery<Long> total = em.createQuery("select count(t)" + DESDE + donde, Long.class);
        donde.valores.forEach(total::setParameter);
        return new PageImpl<>(filas, pageable, total.getSingleResult());
    }

    @Override
    public List<Object[]> resumenPorTipo(UUID userId, FiltroMovimientos filtro) {
        Condiciones donde = new Condiciones(userId, filtro);
        return filas("select t.tipoMovimiento, coalesce(sum(t.importe), 0)" + DESDE + donde
                + " group by t.tipoMovimiento", donde.valores);
    }

    @Override
    public List<Object[]> totalesPorDia(UUID userId, FiltroMovimientos filtro, LocalDate desde, LocalDate hasta) {
        Condiciones donde = new Condiciones(userId, filtro);
        donde.y("t.fechaTransaccion between :diaDesde and :diaHasta", Map.of("diaDesde", desde, "diaHasta", hasta));
        return filas("select t.fechaTransaccion, count(t), sum(case when t.tipoMovimiento in ("
                + "com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO, "
                + "com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO) then t.importe else null end)"
                + DESDE + donde + " group by t.fechaTransaccion", donde.valores);
    }

    private List<Object[]> filas(String jpql, Map<String, Object> valores) {
        Query consulta = em.createQuery(jpql, Object[].class);
        valores.forEach(consulta::setParameter);
        @SuppressWarnings("unchecked")
        List<Object[]> filas = consulta.getResultList();
        return filas;
    }

    /** Las condiciones de los filtros que se han pedido, con sus valores siempre como parámetros. */
    private static final class Condiciones {
        private final StringBuilder texto = new StringBuilder("t.user.id = :userId");
        private final Map<String, Object> valores = new HashMap<>();

        Condiciones(UUID userId, FiltroMovimientos f) {
            valores.put("userId", userId);
            if (!f.tipo().isEmpty()) y("t.tipoMovimiento in :tipos", Map.of("tipos", f.tipo()));
            if (f.cuentaId().isEmpty()) {
                y("(t.transferenciaId is null or t.importe < 0)", Map.of());
            } else {
                y("t.cuenta.id in :cuentas and (t.transferenciaId is null or t.importe < 0 "
                        + "or t.cuentaContrapartida.id is null or t.cuentaContrapartida.id not in :cuentas)",
                        Map.of("cuentas", f.cuentaId()));
            }
            if (!f.categoriaId().isEmpty()) y("c.id in :categorias", Map.of("categorias", f.categoriaId()));
            if (f.anio() != null) y("year(t.fechaTransaccion) = :anio", Map.of("anio", f.anio()));
            if (f.mes() != null) y("month(t.fechaTransaccion) = :mes", Map.of("mes", f.mes()));
            if (f.desde() != null) y("t.fechaTransaccion >= :desde", Map.of("desde", f.desde()));
            if (f.hasta() != null) y("t.fechaTransaccion <= :hasta", Map.of("hasta", f.hasta()));
            if (f.importeMin() != null) y("abs(t.importe) >= :minimo", Map.of("minimo", f.importeMin()));
            if (f.importeMax() != null) y("abs(t.importe) <= :maximo", Map.of("maximo", f.importeMax()));
            if (f.q() != null && !f.q().isBlank()) {
                y("(lower(t.descripcion) like :q or lower(c.nombreCategoria) like :q)",
                        Map.of("q", "%" + f.q().toLowerCase() + "%"));
            }
        }

        void y(String condicion, Map<String, Object> suyos) {
            texto.append(" and ").append(condicion);
            valores.putAll(suyos);
        }

        @Override
        public String toString() {
            return texto.toString();
        }
    }
}
