package com.example.finanzas.service.impl;

import com.example.finanzas.dto.hucha.ActividadHuchaResponse;
import com.example.finanzas.dto.hucha.ActividadHuchaResponse.Apunte;
import com.example.finanzas.dto.hucha.AsignarDineroDTO;
import com.example.finanzas.dto.hucha.CrearHuchasDTO;
import com.example.finanzas.dto.hucha.EditarHuchaDTO;
import com.example.finanzas.dto.hucha.HuchaResponse;
import com.example.finanzas.dto.hucha.HuchaResponse.EstadoHucha;
import com.example.finanzas.dto.hucha.MovimientoDeHuchaResponse;
import com.example.finanzas.dto.hucha.ResumenHuchasResponse;
import com.example.finanzas.dto.hucha.ResumenHuchasResponse.CuentaHuchas;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.HuchaEntity;
import com.example.finanzas.model.HuchaMovimientoEntity;
import com.example.finanzas.model.HuchaMovimientoEntity.Origen;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.CuentaRepository;
import com.example.finanzas.repository.HuchaMovimientoRepository;
import com.example.finanzas.repository.HuchaRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.HuchaService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HuchaServiceImpl implements HuchaService {

    private final HuchaRepository repository;
    private final HuchaMovimientoRepository movimientoRepository;
    private final TransaccionRepository transaccionRepository;
    private final CuentaRepository cuentaRepository;
    private final CuentaService cuentaService;
    private final FondosHuchas fondos;

    // ── Lectura ──────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public ResumenHuchasResponse resumen(UserEntity user) {
        List<CuentaEntity> cuentas = cuentaService.getAllCuentas(user).stream()
                .filter(c -> !c.esDeInversion())
                .toList();
        Map<Long, CuentaEntity> porId = cuentas.stream().collect(Collectors.toMap(CuentaEntity::getId, Function.identity()));
        Map<Long, BigDecimal> guardado = porClave(movimientoRepository.sumaPorHucha(user.getId()));
        Map<Long, BigDecimal> gastado = porClave(transaccionRepository.gastadoPorHucha(user.getId()));
        YearMonth hoy = YearMonth.now();

        List<HuchaResponse> huchas = repository.delUsuario(user.getId()).stream()
                .map(h -> respuesta(h,
                        h.isTodaLaCuenta() ? saldoDeToda(h, porId) : guardado.getOrDefault(h.getId(), BigDecimal.ZERO),
                        gastado.getOrDefault(h.getId(), BigDecimal.ZERO).negate(), hoy))
                .toList();
        List<HuchaResponse> activas = huchas.stream().filter(h -> h.archivadaEl() == null).toList();
        Map<Long, BigDecimal> enHuchas = activas.stream().collect(Collectors.groupingBy(HuchaResponse::cuentaId,
                Collectors.reducing(BigDecimal.ZERO, HuchaResponse::disponible, BigDecimal::add)));

        return new ResumenHuchasResponse(
                huchas,
                cuentas.stream()
                        .filter(c -> c.getCerradaEl() == null)
                        .map(c -> {
                            BigDecimal suyas = enHuchas.getOrDefault(c.getId(), BigDecimal.ZERO);
                            return new CuentaHuchas(c.getId(), c.getNombreCuenta(), c.getSaldo(), suyas,
                                    c.getSaldo().subtract(suyas), c.isParaHuchas());
                        })
                        .toList(),
                suma(activas.stream().filter(h -> h.falta() != null && h.falta().signum() > 0)
                        .map(HuchaResponse::aportacionMes)),
                movimientoRepository.apartadoEntre(user.getId(), hoy.atDay(1), hoy.atEndOfMonth()),
                suma(activas.stream().map(HuchaResponse::haceFaltaMes)));
    }

    /** Archivada ya no es la dueña del saldo: su cuenta puede tener otras huchas. */
    private static BigDecimal saldoDeToda(HuchaEntity hucha, Map<Long, CuentaEntity> cuentas) {
        CuentaEntity cuenta = cuentas.get(hucha.getCuenta().getId());
        return hucha.estaArchivada() || cuenta == null ? BigDecimal.ZERO : cuenta.getSaldo();
    }

    private static BigDecimal suma(java.util.stream.Stream<BigDecimal> importes) {
        return importes.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Map<Long, BigDecimal> porClave(List<Object[]> filas) {
        Map<Long, BigDecimal> mapa = new HashMap<>();
        filas.forEach(f -> mapa.put(((Number) f[0]).longValue(), (BigDecimal) f[1]));
        return mapa;
    }

    static HuchaResponse respuesta(HuchaEntity h, BigDecimal guardado, BigDecimal gastado, YearMonth hoy) {
        BigDecimal disponible = guardado.subtract(gastado);
        BigDecimal avance = h.isBajaAlGastar() ? disponible : guardado;
        BigDecimal falta = h.getMeta() == null ? null : h.getMeta().subtract(avance).max(BigDecimal.ZERO);
        YearMonth fecha = h.getFechaMeta() == null ? null : YearMonth.from(h.getFechaMeta());
        BigDecimal mes = h.getAportacionMes();
        long quedan = fecha == null ? 0 : hoy.until(fecha, ChronoUnit.MONTHS);

        BigDecimal haceFalta = null;
        EstadoHucha estado = null;
        Integer diferencia = null;
        if (falta != null && falta.signum() == 0) {
            estado = EstadoHucha.CONSEGUIDA;
        } else if (falta != null && fecha != null) {
            if (quedan <= 0) {
                estado = EstadoHucha.FUERA_DE_PLAZO;
            } else {
                haceFalta = falta.divide(BigDecimal.valueOf(quedan), 2, RoundingMode.CEILING);
                if (mes != null && mes.signum() > 0) {
                    BigDecimal necesarios = falta.divide(mes, 0, RoundingMode.CEILING);
                    int signo = necesarios.compareTo(BigDecimal.valueOf(quedan));
                    estado = signo < 0 ? EstadoHucha.ADELANTADA : signo == 0 ? EstadoHucha.EN_PLAZO : EstadoHucha.EN_RIESGO;
                    if (signo != 0) {
                        diferencia = necesarios.subtract(BigDecimal.valueOf(quedan)).abs()
                                .min(BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
                    }
                }
            }
        }
        return new HuchaResponse(h.getId(), h.getCuenta().getId(), h.getCuenta().getNombreCuenta(), h.getNombre(),
                h.getImagen(), h.getMeta(), fecha, mes, h.isBajaAlGastar(), h.isTodaLaCuenta(), h.getArchivadaEl(),
                guardado, gastado, disponible, avance, falta, haceFalta, estado, diferencia);
    }

    @Override
    @Transactional(readOnly = true)
    public ActividadHuchaResponse actividad(Long id, UserEntity user) {
        HuchaEntity hucha = fondos.cargar(id, user);
        List<Apunte> apuntes = new ArrayList<>();
        BigDecimal inicial = BigDecimal.ZERO;
        if (hucha.isTodaLaCuenta() && !hucha.estaArchivada()) {
            inicial = hucha.getCuenta().getSaldoInicial();
            transaccionRepository.deCuenta(hucha.getCuenta().getId()).forEach(t -> apuntes.add(Apunte.from(t)));
        } else {
            movimientoRepository.findByHuchaId(id).forEach(m -> apuntes.add(Apunte.from(m, otraHucha(m))));
            transaccionRepository.deHucha(id).forEach(t -> apuntes.add(Apunte.from(t)));
        }
        apuntes.sort(Comparator.comparing(Apunte::fecha, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(a -> a.movimientoId() != null ? a.movimientoId() : a.transaccionId())
                .reversed());
        return new ActividadHuchaResponse(inicial, apuntes);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MovimientoDeHuchaResponse> movimientosDeCuenta(Long cuentaId, UserEntity user) {
        cargarCuenta(cuentaId, user);
        Map<String, String> desde = movimientoRepository.salidasDeTraspasos(cuentaId).stream()
                .collect(Collectors.toMap(HuchaMovimientoEntity::getTraspasoId, m -> m.getHucha().getNombre(), (a, b) -> a));
        return movimientoRepository.deCuenta(cuentaId).stream()
                .map(m -> new MovimientoDeHuchaResponse(m.getId(), m.getHucha().getId(), m.getHucha().getNombre(),
                        m.getFecha(), m.getImporte(), m.getDescripcion(), m.getOrigen(),
                        m.getTraspasoId() == null ? null : desde.get(m.getTraspasoId())))
                .toList();
    }

    private String otraHucha(HuchaMovimientoEntity m) {
        if (m.getTraspasoId() == null) {
            return null;
        }
        return movimientoRepository.findByTraspasoId(m.getTraspasoId()).stream()
                .filter(o -> !o.getId().equals(m.getId()))
                .map(o -> o.getHucha().getNombre())
                .findFirst().orElse(null);
    }

    // ── Huchas ───────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void crear(CrearHuchasDTO dto, UserEntity user) {
        int orden = repository.delUsuario(user.getId()).stream().mapToInt(HuchaEntity::getOrden).max().orElse(-1);
        for (CrearHuchasDTO.Nueva nueva : dto.huchas()) {
            CuentaEntity cuenta = cargarCuenta(nueva.cuentaId(), user);
            if (cuenta.getCerradaEl() != null) {
                throw new IllegalStateException("La cuenta " + cuenta.getNombreCuenta() + " está cerrada");
            }
            if (!cuenta.isParaHuchas()) {
                throw new IllegalStateException("La cuenta " + cuenta.getNombreCuenta()
                        + " no se usa para huchas. Actívala en «Elegir cuentas».");
            }
            exigirSitio(cuenta, nueva.todaLaCuenta());
            BigDecimal guardado = nueva.todaLaCuenta() || nueva.guardado() == null ? BigDecimal.ZERO : nueva.guardado();
            if (nueva.faltaEnElSaldo() && !nueva.todaLaCuenta()) {
                cuenta.setSaldoInicial(cuenta.getSaldoInicial().add(guardado));
                cuentaRepository.save(cuenta);
            } else {
                exigirLibre(cuenta, guardado);
            }

            HuchaEntity hucha = new HuchaEntity();
            hucha.setUser(user);
            hucha.setCuenta(cuenta);
            hucha.setTodaLaCuenta(nueva.todaLaCuenta());
            hucha.setOrden(++orden);
            aplicar(hucha, nueva.nombre(), nueva.imagen(), nueva.meta(), nueva.fechaMeta(), nueva.aportacionMes(),
                    nueva.bajaAlGastar());
            repository.save(hucha);
            if (guardado.signum() > 0) {
                movimientoRepository.save(new HuchaMovimientoEntity(hucha, LocalDate.now(), guardado, Origen.INICIAL));
            }
        }
    }

    @Override
    @Transactional
    public void editar(Long id, EditarHuchaDTO dto, UserEntity user) {
        HuchaEntity hucha = fondos.cargar(id, user);
        aplicar(hucha, dto.nombre(), dto.imagen(), dto.meta(), dto.fechaMeta(), dto.aportacionMes(), dto.bajaAlGastar());
        repository.save(hucha);
    }

    private static void aplicar(HuchaEntity hucha, String nombre, String imagen, BigDecimal meta, YearMonth fecha,
                                BigDecimal aportacion, boolean bajaAlGastar) {
        if (fecha != null && meta == null) {
            throw new IllegalArgumentException("Con fecha hace falta una meta");
        }
        hucha.setNombre(nombre.strip());
        hucha.setImagen(imagen);
        hucha.setMeta(meta);
        hucha.setFechaMeta(fecha == null ? null : fecha.atDay(1));
        hucha.setAportacionMes(aportacion == null || aportacion.signum() == 0 ? null : aportacion);
        hucha.setBajaAlGastar(bajaAlGastar);
    }

    @Override
    @Transactional
    public void ordenar(List<Long> ids, UserEntity user) {
        Map<Long, HuchaEntity> activas = repository.delUsuario(user.getId()).stream()
                .filter(h -> !h.estaArchivada())
                .collect(Collectors.toMap(HuchaEntity::getId, Function.identity()));
        if (ids.size() != activas.size() || !activas.keySet().equals(new HashSet<>(ids))) {
            throw new IllegalStateException("Las huchas han cambiado. Recarga la página y vuelve a ordenarlas.");
        }
        for (int i = 0; i < ids.size(); i++) {
            activas.get(ids.get(i)).setOrden(i);
        }
        repository.saveAll(activas.values());
    }

    @Override
    @Transactional
    public void archivar(Long id, UserEntity user) {
        HuchaEntity hucha = fondos.cargar(id, user);
        if (hucha.estaArchivada()) {
            throw new IllegalStateException("La hucha ya está archivada");
        }
        BigDecimal queda = hucha.isTodaLaCuenta() ? BigDecimal.ZERO : fondos.disponible(hucha);
        if (queda.signum() != 0) {
            movimientoRepository.save(
                    new HuchaMovimientoEntity(hucha, LocalDate.now(), queda.negate(), Origen.ARCHIVO));
        }
        hucha.setArchivadaEl(LocalDate.now());
        repository.save(hucha);
    }

    @Override
    @Transactional
    public void recuperar(Long id, UserEntity user) {
        HuchaEntity hucha = fondos.cargar(id, user);
        if (!hucha.estaArchivada()) {
            throw new IllegalStateException("La hucha no está archivada");
        }
        if (hucha.getCuenta().getCerradaEl() != null) {
            throw new IllegalStateException("Su cuenta está cerrada: reábrela antes");
        }
        exigirSitio(hucha.getCuenta(), hucha.isTodaLaCuenta());
        hucha.setArchivadaEl(null);
        hucha.getCuenta().setParaHuchas(true);
        repository.save(hucha);
    }

    @Override
    @Transactional
    public void borrar(Long id, UserEntity user) {
        repository.delete(fondos.cargar(id, user));
    }

    @Override
    @Transactional
    public void usarCuenta(Long cuentaId, boolean paraHuchas, UserEntity user) {
        CuentaEntity cuenta = cargarCuenta(cuentaId, user);
        if (!paraHuchas && !fondos.activas(cuentaId).isEmpty()) {
            throw new IllegalStateException("La cuenta tiene huchas: archívalas antes");
        }
        cuenta.setParaHuchas(paraHuchas);
        cuentaRepository.save(cuenta);
    }

    // ── Asignar dinero ───────────────────────────────────────────────────────

    @Override
    @Transactional
    public void asignar(AsignarDineroDTO dto, UserEntity user) {
        if (dto.desdeHuchaId() == null && dto.aHuchaId() == null) {
            throw new IllegalArgumentException("Elige una hucha");
        }
        if (Objects.equals(dto.desdeHuchaId(), dto.aHuchaId())) {
            throw new IllegalArgumentException("El origen y el destino no pueden ser el mismo");
        }
        Long cuentaId = fondos.cargar(dto.aHuchaId() != null ? dto.aHuchaId() : dto.desdeHuchaId(), user)
                .getCuenta().getId();
        HuchaEntity desde = dto.desdeHuchaId() == null ? null : fondos.cargarParaMover(dto.desdeHuchaId(), cuentaId, user);
        HuchaEntity hacia = dto.aHuchaId() == null ? null : fondos.cargarParaMover(dto.aHuchaId(), cuentaId, user);
        if (desde != null) {
            fondos.exigirQueHaya(desde, dto.importe());
        } else {
            exigirLibre(hacia.getCuenta(), dto.importe());
        }
        String traspaso = desde != null && hacia != null ? UUID.randomUUID().toString() : null;
        if (desde != null) {
            apuntar(desde, dto.importe().negate(), traspaso, dto);
        }
        if (hacia != null) {
            apuntar(hacia, dto.importe(), traspaso, dto);
        }
    }

    private void apuntar(HuchaEntity hucha, BigDecimal importe, String traspaso, AsignarDineroDTO dto) {
        HuchaMovimientoEntity m = new HuchaMovimientoEntity(hucha, dto.fecha(), importe, Origen.ASIGNADO);
        m.setTraspasoId(traspaso);
        m.setEnPresupuesto(dto.enPresupuesto());
        movimientoRepository.save(m);
    }

    @Override
    @Transactional
    public void borrarMovimiento(Long id, UserEntity user) {
        HuchaMovimientoEntity movimiento = movimientoRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Movimiento no encontrado con id " + id));
        fondos.cargar(movimiento.getHucha().getId(), user);
        List<HuchaMovimientoEntity> lados = movimiento.getTraspasoId() == null
                ? List.of(movimiento)
                : movimientoRepository.findByTraspasoId(movimiento.getTraspasoId());
        for (HuchaMovimientoEntity lado : lados) {
            if (lado.getHucha().estaArchivada()) {
                throw new IllegalStateException("La hucha " + lado.getHucha().getNombre() + " está archivada: recupérala antes");
            }
            if (lado.getImporte().signum() > 0) {
                fondos.exigirQueHaya(lado.getHucha(), lado.getImporte());
            }
        }
        movimientoRepository.deleteAll(lados);
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    /** Una hucha que usa toda la cuenta no convive con otras. */
    private void exigirSitio(CuentaEntity cuenta, boolean toda) {
        List<HuchaEntity> activas = fondos.activas(cuenta.getId());
        if (toda && !activas.isEmpty()) {
            throw new IllegalStateException(cuenta.getNombreCuenta() + " ya tiene otra hucha: no se puede usar todo su saldo");
        }
        if (activas.stream().anyMatch(HuchaEntity::isTodaLaCuenta)) {
            throw new IllegalStateException("Todo el saldo de " + cuenta.getNombreCuenta() + " ya está en otra hucha");
        }
    }

    private void exigirLibre(CuentaEntity cuenta, BigDecimal importe) {
        BigDecimal libre = fondos.libre(cuenta);
        if (importe.signum() > 0 && libre.compareTo(importe) < 0) {
            throw new IllegalArgumentException("En " + cuenta.getNombreCuenta() + " solo hay "
                    + FondosHuchas.euros(libre) + " libres");
        }
    }

    private CuentaEntity cargarCuenta(Long id, UserEntity user) {
        CuentaEntity cuenta = cuentaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Cuenta no encontrada con id " + id));
        if (!cuenta.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a esta cuenta");
        }
        if (cuenta.esDeInversion()) {
            throw new IllegalArgumentException("Las huchas van en cuentas corrientes");
        }
        return cuenta;
    }
}
