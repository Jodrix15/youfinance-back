package com.example.finanzas.service.impl;

import com.example.finanzas.dto.movimiento.FiltroMovimientos;
import com.example.finanzas.dto.movimiento.MovimientoResponse;
import com.example.finanzas.dto.movimiento.MovimientosPageResponse;
import com.example.finanzas.dto.movimiento.TotalDiaResponse;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.model.Gastos.PagoRecurrente;
import com.example.finanzas.model.PrestamoEntity;
import com.example.finanzas.repository.PrestamoRepository;
import com.example.finanzas.repository.RecurrentePagoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.MovimientoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MovimientoServiceImpl implements MovimientoService {

    /** Campos por los que se puede ordenar: el orden llega en la URL y no debe alcanzar otras entidades. */
    private static final Set<String> CAMPOS_ORDEN = Set.of(
            "fechaTransaccion", "categoria.nombreCategoria", "cuenta.nombreCuenta", "tipoMovimiento", "importe", "descripcion", "id");

    private final TransaccionRepository repository;
    private final RecurrentePagoRepository pagoRepository;
    private final PrestamoRepository prestamoRepository;

    @Override
    public MovimientosPageResponse buscar(UserEntity user, FiltroMovimientos filtro, Pageable pageable) {
        Page<TransaccionEntity> page = repository.buscar(user.getId(), filtro, ordenEstable(pageable));
        List<Long> ids = page.getContent().stream().map(TransaccionEntity::getId).toList();
        List<MovimientoResponse> contenido = conEnlaces(page.getContent(),
                ids.isEmpty() ? List.of() : pagoRepository.deMovimientos(ids),
                ids.isEmpty() ? List.of() : prestamoRepository.deMovimientos(ids));

        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        BigDecimal inversiones = BigDecimal.ZERO;
        for (Object[] fila : repository.resumenPorTipo(user.getId(), filtro)) {
            TipoMovimientoEnum t = (TipoMovimientoEnum) fila[0];
            BigDecimal total = new BigDecimal(fila[1].toString());
            // El importe se guarda con signo; para los KPIs mostramos magnitudes.
            switch (t) {
                case INGRESO -> ingresos = total;
                case GASTO -> gastos = total.abs();
                case INVERSION -> inversiones = total.abs();
                // Un traspaso entre cuentas propias no es ni ingreso ni gasto:
                // no entra en ningún KPI (y sus dos apuntes se anulan entre sí).
                case TRANSFERENCIA -> { }
            }
        }

        return new MovimientosPageResponse(
                contenido,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                ingresos,
                gastos,
                inversiones,
                ingresos.subtract(gastos),
                totalesPorDia(user, filtro, page)
        );
    }

    /** Totales de los días de la página; solo si va ordenada por fecha. */
    private List<TotalDiaResponse> totalesPorDia(UserEntity user, FiltroMovimientos filtro,
                                                 Page<TransaccionEntity> page) {
        boolean porFecha = page.getSort().stream().findFirst()
                .map(o -> "fechaTransaccion".equals(o.getProperty()))
                .orElse(false);
        List<LocalDate> fechas = page.getContent().stream()
                .map(TransaccionEntity::getFechaTransaccion)
                .filter(Objects::nonNull)
                .sorted()
                .toList();
        if (!porFecha || fechas.isEmpty()) {
            return List.of();
        }
        return repository.totalesPorDia(user.getId(), filtro, fechas.get(0), fechas.get(fechas.size() - 1)).stream()
                .map(f -> new TotalDiaResponse((LocalDate) f[0], ((Number) f[1]).longValue(), (BigDecimal) f[2]))
                .toList();
    }

    /**
     * Reescribe el orden "categoria.nombreCategoria" para que use el alias del
     * LEFT JOIN declarado en la consulta. Si se dejara la ruta implícita,
     * Hibernate generaría un INNER JOIN en el ORDER BY y las transferencias
     * (que no tienen categoría) desaparecerían del listado al ordenar por ella.
     * <p>
     * Añade además el id como desempate: varios movimientos comparten fecha y sin
     * él la base de datos puede repetir uno en dos páginas y saltarse otro.
     */
    private static Pageable ordenEstable(Pageable pageable) {
        if (pageable.getSort().isUnsorted()) {
            return pageable;
        }
        if (pageable.getSort().stream().anyMatch(o -> !CAMPOS_ORDEN.contains(o.getProperty()))) {
            throw new IllegalArgumentException("No se puede ordenar por ese campo");
        }
        List<Sort.Order> ordenes = new ArrayList<>(pageable.getSort().stream()
                .map(o -> "categoria.nombreCategoria".equals(o.getProperty())
                        ? new Sort.Order(o.getDirection(), "c.nombreCategoria")
                        : o)
                .toList());
        ordenes.add(new Sort.Order(ordenes.get(0).getDirection(), "id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(ordenes));
    }

    @Override
    public List<MovimientoResponse> getTodas(UserEntity user) {
        return conEnlaces(repository.findAllByUserIdFetch(user.getId()), pagoRepository.delUsuario(user.getId()),
                prestamoRepository.delUsuario(user.getId()));
    }

    /** Añade a cada movimiento el recurrente que paga, quién debe parte de él y qué préstamo devuelve. */
    private static List<MovimientoResponse> conEnlaces(List<TransaccionEntity> movimientos, List<PagoRecurrente> pagos,
                                                       List<PrestamoEntity> prestamos) {
        Map<Long, PagoRecurrente> porMovimiento = pagos.stream()
                .collect(Collectors.toMap(PagoRecurrente::transaccionId, Function.identity()));
        Map<Long, List<PrestamoEntity>> prestados = prestamos.stream()
                .filter(p -> p.getTransaccion() != null)
                .sorted(Comparator.comparing(PrestamoEntity::getId))
                .collect(Collectors.groupingBy(p -> p.getTransaccion().getId()));
        Map<Long, PrestamoEntity> devueltos = new HashMap<>();
        prestamos.forEach(p -> p.getCobros().forEach(c -> devueltos.put(c.getTransaccion().getId(), p)));
        return movimientos.stream()
                .map(t -> MovimientoResponse.from(t, porMovimiento.get(t.getId()),
                        prestados.getOrDefault(t.getId(), List.of()), devueltos.get(t.getId())))
                .toList();
    }
}
