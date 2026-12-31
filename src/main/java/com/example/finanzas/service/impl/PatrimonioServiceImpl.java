package com.example.finanzas.service.impl;

import com.example.finanzas.dto.patrimonio.*;
import com.example.finanzas.model.*;
import com.example.finanzas.model.enums.PlataformaInversionEnum;
import com.example.finanzas.model.enums.TipoDeudaEnum;
import com.example.finanzas.repository.*;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.DeudaService;
import com.example.finanzas.service.PatrimonioService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El valor de hoy es el mismo que enseña el resto de la app. El de un día pasado:
 * <ul>
 *   <li>Dinero en cuentas: el saldo de hoy menos lo que se movió después.</li>
 *   <li>Posiciones: el último valor apuntado hasta ese día ({@link HistorialInversiones}).</li>
 *   <li>Deudas: lo pendiente hoy menos lo que cambió después.</li>
 * </ul>
 * Si de algo no se sabe el valor, el total de ese día es null: nunca se cuenta como 0.
 */
@Service
@RequiredArgsConstructor
public class PatrimonioServiceImpl implements PatrimonioService {

    private static final String SIN_CUENTA = "i-0";

    private final CuentaService cuentaService;
    private final DeudaService deudaService;
    private final CuentaRepository cuentaRepository;
    private final DeudaRepository deudaRepository;
    private final InversionRepository inversionRepository;
    private final TransaccionRepository transaccionRepository;
    private final DeudaCambioRepository cambioRepository;
    private final PatrimonioSnapshotRepository fotoRepository;
    private final GrupoCuentaRepository grupoRepository;
    private final HistorialInversiones historial;

    // ── Lectura ──────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public PatrimonioResponse getActual(UserEntity user) {
        LocalDate hoy = LocalDate.now();
        BigDecimal activos = BigDecimal.ZERO;
        BigDecimal deudas = BigDecimal.ZERO;
        List<ElementoPatrimonioResponse> filas = new ArrayList<>();
        for (Elemento e : cargar(user, hoy)) {
            filas.add(new ElementoPatrimonioResponse(e.clave, e.id, e.clase, e.nombre, e.grupo, e.plataforma(),
                    e.tipoDeuda(), e.acreedor(), e.hoy(), e.actualizado(hoy), e.oculta, e.excluida, e.cerradaEl()));
            if (e.excluida) {
                continue;
            }
            if (e.clase == ClaseElemento.DEUDA) {
                deudas = deudas.add(e.hoy());
            } else {
                activos = activos.add(e.hoy());
            }
        }
        return new PatrimonioResponse(activos.subtract(deudas), activos, deudas, grupos(user), filas);
    }

    private List<GrupoResponse> grupos(UserEntity user) {
        List<GrupoResponse> grupos = new ArrayList<>();
        for (ClaseElemento clase : ClaseElemento.values()) {
            grupos.add(new GrupoResponse(clase.name(), null, null, clase == ClaseElemento.DEUDA));
        }
        grupoRepository.findByUserIdOrderById(user.getId()).forEach(g -> grupos.add(respuesta(g)));
        return grupos;
    }

    @Override
    @Transactional(readOnly = true)
    public EvolucionResponse getEvolucion(UserEntity user, Rango rango, Paso paso, Set<String> solo) {
        LocalDate hoy = LocalDate.now();
        List<Elemento> todos = cargar(user, hoy);
        List<Elemento> elegidos = todos.stream()
                .filter(e -> solo.isEmpty() ? !e.excluida : solo.contains(e.clave))
                .toList();
        NavigableMap<LocalDate, PatrimonioSnapshotEntity> fotos = fotos(user);
        LocalDate primerDato = primerDato(elegidos, fotos, hoy);
        LocalDate pedido = paso == Paso.AUTO ? inicio(rango, primerDato, hoy) : LocalDate.MIN;
        List<LocalDate> fechas = paso == Paso.AUTO
                ? fechas(pedido.isBefore(primerDato) ? primerDato : pedido, hoy)
                : finesDePeriodo(paso, primerDato, hoy);

        // Las fotos antiguas guardan el total de todo: solo valen si no falta nada por incluir.
        boolean fotoInversiones = elegidos.containsAll(deClase(todos, ClaseElemento.INVERSION));
        boolean fotoDeudas = elegidos.containsAll(deClase(todos, ClaseElemento.DEUDA));
        Function<LocalDate, BigDecimal> inversionesDeFoto = f -> fotoInversiones
                ? deFoto(fotos, f, PatrimonioSnapshotEntity::getTotalInversiones) : null;
        Function<LocalDate, BigDecimal> deudasDeFoto = f -> fotoDeudas
                ? deFoto(fotos, f, PatrimonioSnapshotEntity::getTotalDeudas) : null;

        List<BigDecimal> total = new ArrayList<>();
        List<BigDecimal> cuentas = new ArrayList<>();
        List<BigDecimal> inversiones = new ArrayList<>();
        List<BigDecimal> deudas = new ArrayList<>();
        LocalDate completoDesde = null;
        Set<String> faltan = new LinkedHashSet<>();
        for (LocalDate f : fechas) {
            BigDecimal enCuentas = elegidos.stream().map(e -> e.efectivo(f)).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal enInversiones = suma(elegidos, f, Elemento::posiciones, inversionesDeFoto);
            BigDecimal enDeudas = suma(elegidos, f, Elemento::deuda, deudasDeFoto);
            boolean completo = enInversiones != null && enDeudas != null;
            cuentas.add(enCuentas);
            inversiones.add(enInversiones);
            deudas.add(enDeudas);
            total.add(completo ? enCuentas.add(enInversiones).subtract(enDeudas) : null);
            if (completo && completoDesde == null) {
                completoDesde = f;
            }
            if (!completo) {
                elegidos.stream()
                        .filter(e -> enInversiones == null && e.posiciones(f).falta()
                                || enDeudas == null && e.deuda(f).falta())
                        .forEach(e -> faltan.add(e.nombre == null ? "" : e.nombre));
            }
        }

        Map<String, List<Elemento>> porGrupo = elegidos.stream()
                .collect(Collectors.groupingBy(e -> e.grupo, LinkedHashMap::new, Collectors.toList()));
        List<EvolucionResponse.Serie> grupos = porGrupo.entrySet().stream()
                .map(g -> new EvolucionResponse.Serie(g.getKey(), fechas.stream().map(f -> {
                    List<Elemento> suyos = g.getValue();
                    boolean todasInv = suyos.containsAll(deClase(todos, ClaseElemento.INVERSION));
                    boolean todasDeu = suyos.containsAll(deClase(todos, ClaseElemento.DEUDA));
                    return valorDeGrupo(suyos, f, todasInv ? inversionesDeFoto : x -> null,
                            todasDeu ? deudasDeFoto : x -> null);
                }).collect(Collectors.toList())))
                .toList();
        List<EvolucionResponse.Serie> series = elegidos.stream()
                .map(e -> new EvolucionResponse.Serie(e.clave,
                        fechas.stream().map(f -> e.valor(f).cantidad()).collect(Collectors.toList())))
                .toList();
        return new EvolucionResponse(paso == Paso.AUTO ? pedido : fechas.get(0), completoDesde,
                List.copyOf(faltan), fechas, total, cuentas, inversiones, deudas, grupos, series);
    }

    // ── Cálculo ──────────────────────────────────────────────────────────────

    /**
     * Un valor pasado. Sin cantidad hay dos casos: falta (existía, pero no se
     * sabe cuánto era) o todavía no estaba apuntado en la app.
     */
    private record Dato(BigDecimal cantidad, boolean falta) {
        static final Dato FALTA = new Dato(null, true);
        static final Dato SIN_APUNTAR = new Dato(null, false);

        static Dato de(BigDecimal cantidad) {
            return new Dato(cantidad, false);
        }
    }

    /** Suma de los elementos; si falta alguno, lo que diga la foto antigua (o null). */
    private static BigDecimal suma(List<Elemento> elementos, LocalDate fecha,
                                   BiFunction<Elemento, LocalDate, Dato> dato,
                                   Function<LocalDate, BigDecimal> foto) {
        BigDecimal suma = BigDecimal.ZERO;
        for (Elemento e : elementos) {
            Dato d = dato.apply(e, fecha);
            if (d.falta()) {
                return foto.apply(fecha);
            }
            if (d.cantidad() != null) {
                suma = suma.add(d.cantidad());
            }
        }
        return suma;
    }

    /** Null si falta algo o si entonces no había nada apuntado en el grupo. */
    private static BigDecimal valorDeGrupo(List<Elemento> elementos, LocalDate fecha,
                                           Function<LocalDate, BigDecimal> inversiones,
                                           Function<LocalDate, BigDecimal> deudas) {
        if (elementos.stream().map(e -> e.valor(fecha)).allMatch(d -> d.cantidad() == null && !d.falta())) {
            return null;
        }
        BigDecimal posiciones = suma(elementos, fecha, Elemento::posiciones, inversiones);
        BigDecimal pendiente = suma(elementos, fecha, Elemento::deuda, deudas);
        if (posiciones == null || pendiente == null) {
            return null;
        }
        // Un grupo es de deudas o de lo demás, así que una de las dos partes es 0.
        return elementos.stream().map(e -> e.efectivo(fecha)).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(posiciones).add(pendiente);
    }

    private static List<Elemento> deClase(List<Elemento> elementos, ClaseElemento clase) {
        return elementos.stream().filter(e -> e.clase == clase).toList();
    }

    private static BigDecimal deFoto(NavigableMap<LocalDate, PatrimonioSnapshotEntity> fotos, LocalDate fecha,
                                     Function<PatrimonioSnapshotEntity, BigDecimal> dato) {
        Map.Entry<LocalDate, PatrimonioSnapshotEntity> foto = fotos.floorEntry(fecha);
        return foto == null ? null : dato.apply(foto.getValue());
    }

    private NavigableMap<LocalDate, PatrimonioSnapshotEntity> fotos(UserEntity user) {
        NavigableMap<LocalDate, PatrimonioSnapshotEntity> fotos = new TreeMap<>();
        for (PatrimonioSnapshotEntity f : fotoRepository.findByUserIdOrderByMesAsc(user.getId())) {
            fotos.put(f.getActualizadoEn().atZone(ZoneId.systemDefault()).toLocalDate(), f);
        }
        return fotos;
    }

    private static LocalDate primerDato(List<Elemento> elementos, NavigableMap<LocalDate, ?> fotos, LocalDate hoy) {
        LocalDate primero = hoy;
        for (Elemento e : elementos) {
            LocalDate suyo = e.primerDato();
            if (suyo != null && suyo.isBefore(primero)) {
                primero = suyo;
            }
        }
        return !fotos.isEmpty() && elementos.stream().anyMatch(e -> e.clase != ClaseElemento.CORRIENTE)
                && fotos.firstKey().isBefore(primero) ? fotos.firstKey() : primero;
    }

    private static LocalDate inicio(Rango rango, LocalDate primerDato, LocalDate hoy) {
        return switch (rango) {
            case M1 -> hoy.minusMonths(1);
            case M3 -> hoy.minusMonths(3);
            case M6 -> hoy.minusMonths(6);
            case ANIO -> hoy.withDayOfYear(1);
            case A1 -> hoy.minusYears(1);
            case TODO -> primerDato;
        };
    }

    /** Cada día hasta un año; en periodos más largos, cada semana. Siempre con el primero y con hoy. */
    private static List<LocalDate> fechas(LocalDate desde, LocalDate hoy) {
        int salto = ChronoUnit.DAYS.between(desde, hoy) > 366 ? 7 : 1;
        List<LocalDate> fechas = new ArrayList<>();
        for (LocalDate f = desde; f.isBefore(hoy); f = f.plusDays(salto)) {
            fechas.add(f);
        }
        fechas.add(hoy);
        return fechas;
    }

    /** Último día de los 12 meses u 8 trimestres más recientes con datos; el actual, hasta hoy. */
    private static List<LocalDate> finesDePeriodo(Paso paso, LocalDate primerDato, LocalDate hoy) {
        int meses = paso == Paso.MES ? 1 : 3;
        int cuantos = paso == Paso.MES ? 12 : 8;
        LinkedList<LocalDate> fechas = new LinkedList<>(List.of(hoy));
        YearMonth mes = YearMonth.from(hoy).minusMonths(paso == Paso.MES ? 1 : (hoy.getMonthValue() - 1) % 3 + 1);
        while (fechas.size() < cuantos && !mes.atEndOfMonth().isBefore(primerDato)) {
            fechas.addFirst(mes.atEndOfMonth());
            mes = mes.minusMonths(meses);
        }
        return fechas;
    }

    private List<Elemento> cargar(UserEntity user, LocalDate hoy) {
        Map<Long, List<InversionEntity>> posiciones = inversionRepository.findByUserId(user.getId()).stream()
                .collect(Collectors.groupingBy(i -> HistorialInversiones.clave(i.getCuenta())));
        Map<Long, List<InversionValorEntity>> valores = historial.porCuenta(user);
        Map<Long, NavigableMap<LocalDate, BigDecimal>> movimientos = new HashMap<>();
        for (Object[] fila : transaccionRepository.sumaPorCuentaYDia(user.getId())) {
            movimientos.computeIfAbsent(((Number) fila[0]).longValue(), k -> new TreeMap<>())
                    .put((LocalDate) fila[1], new BigDecimal(fila[2].toString()));
        }
        List<Elemento> elementos = new ArrayList<>();
        for (CuentaEntity c : cuentaService.getAllCuentas(user)) {
            elementos.add(new Elemento(c, movimientos.get(c.getId()), posiciones.get(c.getId()), valores.get(c.getId()), hoy));
        }
        List<InversionEntity> sueltas = posiciones.get(HistorialInversiones.SIN_CUENTA);
        List<InversionValorEntity> valoresSueltos = valores.get(HistorialInversiones.SIN_CUENTA);
        if (sueltas != null || valoresSueltos != null) {
            elementos.add(new Elemento(null, null, sueltas, valoresSueltos, hoy));
        }
        Map<Long, NavigableMap<LocalDate, BigDecimal>> cambios = new HashMap<>();
        for (DeudaCambioEntity c : cambioRepository.findByUserId(user.getId())) {
            cambios.computeIfAbsent(c.getDeuda().getId(), k -> new TreeMap<>())
                    .merge(c.getFechaReal(), c.getImporte(), BigDecimal::add);
        }
        for (DeudaEntity d : deudaService.getAllDeudas(user)) {
            elementos.add(new Elemento(d, cambios.get(d.getId()), hoy));
        }
        return elementos;
    }

    /** Una fila de la sección con lo necesario para saber su valor cualquier día. */
    private static final class Elemento {
        final String clave;
        final Long id;
        final ClaseElemento clase;
        final String nombre;
        final String grupo;
        final boolean oculta;
        final boolean excluida;
        private final CuentaEntity cuenta;
        private final DeudaEntity deuda;
        private final LocalDate hoy;
        private final BigDecimal saldo;
        private final BigDecimal enPosiciones;
        private final List<InversionValorEntity> valores;
        /** Suma de los cambios hasta cada día, incluido. */
        private final NavigableMap<LocalDate, BigDecimal> acumulado = new TreeMap<>();

        /** Cuenta, o posiciones sin cuenta si {@code cuenta} es null. */
        Elemento(CuentaEntity cuenta, NavigableMap<LocalDate, BigDecimal> movimientos,
                 List<InversionEntity> posiciones, List<InversionValorEntity> valores, LocalDate hoy) {
            this.cuenta = cuenta;
            this.deuda = null;
            this.hoy = hoy;
            this.id = cuenta != null ? cuenta.getId() : null;
            this.clave = cuenta != null ? "c-" + id : SIN_CUENTA;
            this.clase = cuenta == null || cuenta.esDeInversion() ? ClaseElemento.INVERSION : ClaseElemento.CORRIENTE;
            this.nombre = cuenta != null ? cuenta.getNombreCuenta() : null;
            this.grupo = grupo(cuenta != null ? cuenta.getGrupo() : null, clase);
            this.oculta = cuenta != null && cuenta.isOculta();
            this.excluida = cuenta != null && cuenta.isExcluida();
            this.saldo = cuenta != null ? cuenta.getSaldo() : BigDecimal.ZERO;
            this.enPosiciones = posiciones == null ? BigDecimal.ZERO : posiciones.stream()
                    .map(InversionEntity::getCapitalTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            this.valores = valores != null ? valores : List.of();
            acumular(movimientos);
        }

        Elemento(DeudaEntity deuda, NavigableMap<LocalDate, BigDecimal> cambios, LocalDate hoy) {
            this.cuenta = null;
            this.deuda = deuda;
            this.hoy = hoy;
            this.id = deuda.getId();
            this.clave = "d-" + id;
            this.clase = ClaseElemento.DEUDA;
            this.nombre = deuda.getNombreDeuda();
            this.grupo = grupo(deuda.getGrupo(), clase);
            this.oculta = deuda.isOculta();
            this.excluida = deuda.isExcluida();
            this.saldo = deuda.getCantidadPendiente() != null ? deuda.getCantidadPendiente() : BigDecimal.ZERO;
            this.enPosiciones = BigDecimal.ZERO;
            this.valores = List.of();
            acumular(cambios);
        }

        private static String grupo(GrupoCuentaEntity grupo, ClaseElemento clase) {
            return grupo != null ? "g-" + grupo.getId() : clase.name();
        }

        private void acumular(NavigableMap<LocalDate, BigDecimal> cambios) {
            if (cambios == null) {
                return;
            }
            BigDecimal suma = BigDecimal.ZERO;
            for (Map.Entry<LocalDate, BigDecimal> c : cambios.entrySet()) {
                suma = suma.add(c.getValue());
                acumulado.put(c.getKey(), suma);
            }
        }

        /** Lo que había un día: lo de hoy menos lo que cambió después. Hoy es siempre lo que enseña la app. */
        private BigDecimal deshacer(LocalDate fecha) {
            if (!fecha.isBefore(hoy) || acumulado.isEmpty()) {
                return saldo;
            }
            Map.Entry<LocalDate, BigDecimal> hasta = acumulado.floorEntry(fecha);
            BigDecimal despues = acumulado.lastEntry().getValue()
                    .subtract(hasta != null ? hasta.getValue() : BigDecimal.ZERO);
            return saldo.subtract(despues);
        }

        BigDecimal efectivo(LocalDate fecha) {
            return cuenta == null ? BigDecimal.ZERO : deshacer(fecha);
        }

        Dato posiciones(LocalDate fecha) {
            if (clase != ClaseElemento.INVERSION) {
                return Dato.SIN_APUNTAR;
            }
            if (!fecha.isBefore(hoy)) {
                return Dato.de(enPosiciones);
            }
            InversionValorEntity fila = HistorialInversiones.vigente(valores, fecha);
            if (fila != null) {
                return Dato.de(fila.getValor());
            }
            return valores.stream().anyMatch(InversionValorEntity::isPrimera) ? Dato.FALTA : Dato.SIN_APUNTAR;
        }

        Dato deuda(LocalDate fecha) {
            if (deuda == null) {
                return Dato.SIN_APUNTAR;
            }
            if (!fecha.isBefore(hoy) || !fecha.isBefore(deuda.getHistorialDesde())) {
                return Dato.de(deshacer(fecha));
            }
            return deuda.isHistorialIncompleto() ? Dato.FALTA : Dato.SIN_APUNTAR;
        }

        Dato valor(LocalDate fecha) {
            if (deuda != null) {
                return deuda(fecha);
            }
            Dato posiciones = posiciones(fecha);
            if (posiciones.falta() || cuenta == null) {
                return posiciones;
            }
            return Dato.de(efectivo(fecha).add(posiciones.cantidad() != null ? posiciones.cantidad() : BigDecimal.ZERO));
        }

        BigDecimal hoy() {
            return saldo.add(enPosiciones);
        }

        LocalDate primerDato() {
            LocalDate primero = deuda != null ? deuda.getHistorialDesde()
                    : valores.isEmpty() ? null : valores.get(0).getFecha();
            if (deuda == null && !acumulado.isEmpty() && (primero == null || acumulado.firstKey().isBefore(primero))) {
                primero = acumulado.firstKey();
            }
            return primero;
        }

        /** De las inversiones interesa cuándo se apuntó su valor; de lo demás, su último movimiento. */
        LocalDate actualizado(LocalDate hoy) {
            InversionValorEntity fila = HistorialInversiones.vigente(valores, hoy);
            if (fila != null) {
                return fila.getFecha();
            }
            return acumulado.floorKey(hoy);
        }

        PlataformaInversionEnum plataforma() {
            return cuenta != null ? cuenta.getPlataforma() : null;
        }

        TipoDeudaEnum tipoDeuda() {
            return deuda != null ? deuda.getTipo() : null;
        }

        String acreedor() {
            return deuda != null ? deuda.getAcreedor() : null;
        }

        LocalDate cerradaEl() {
            return cuenta != null ? cuenta.getCerradaEl() : null;
        }
    }

    // ── Cambios ──────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void cambiarElemento(String clave, CambiarElementoDTO dto, UserEntity user) {
        String nombre = dto.nombre() == null ? null : dto.nombre().strip();
        if (nombre != null && nombre.isEmpty()) {
            throw new IllegalArgumentException("El nombre no puede quedar vacío");
        }
        if (clave.startsWith("d-")) {
            DeudaEntity deuda = deudaService.getDeuda(id(clave), user);
            if (dto.saldoActual() != null) {
                throw new IllegalArgumentException("Lo pendiente de una deuda se cambia en Deudas");
            }
            if (nombre != null) deuda.setNombreDeuda(nombre);
            if (dto.oculta() != null) deuda.setOculta(dto.oculta());
            if (dto.excluida() != null) deuda.setExcluida(dto.excluida());
            if (dto.grupoId() != null) deuda.setGrupo(grupoPara(dto.grupoId(), true, user));
            deudaRepository.save(deuda);
            return;
        }
        CuentaEntity cuenta = cuenta(clave, user);
        if (nombre != null) cuenta.setNombreCuenta(nombre);
        if (dto.oculta() != null) cuenta.setOculta(dto.oculta());
        if (dto.excluida() != null) cuenta.setExcluida(dto.excluida());
        if (dto.grupoId() != null) cuenta.setGrupo(grupoPara(dto.grupoId(), false, user));
        if (dto.saldoActual() != null) {
            if (cuenta.esDeInversion()) {
                throw new IllegalArgumentException("El valor de una cuenta de inversión se cambia en Inversiones");
            }
            if (cuenta.getCerradaEl() != null) {
                throw new IllegalStateException("La cuenta está cerrada: reábrela para cambiar su saldo");
            }
            cuenta.setSaldoInicial(cuenta.getSaldoInicial().add(dto.saldoActual().subtract(cuenta.getSaldo())));
        }
        cuentaRepository.save(cuenta);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ValorMesResponse> getValores(String clave, UserEntity user) {
        List<InversionValorEntity> filas = historial.porCuenta(user)
                .getOrDefault(HistorialInversiones.clave(cuentaDeInversion(clave, user)), List.of());
        List<ValorMesResponse> meses = new ArrayList<>();
        YearMonth actual = YearMonth.now();
        for (int i = 12; i >= 1; i--) {
            YearMonth mes = actual.minusMonths(i);
            InversionValorEntity fila = HistorialInversiones.vigente(filas, mes.atEndOfMonth());
            meses.add(new ValorMesResponse(mes, fila != null ? fila.getValor() : null,
                    fila != null && fila.getFecha().isBefore(mes.atDay(1))));
        }
        return meses;
    }

    @Override
    @Transactional
    public List<ValorMesResponse> corregirValores(String clave, CorregirValoresDTO dto, UserEntity user) {
        CuentaEntity cuenta = cuentaDeInversion(clave, user);
        for (CorregirValoresDTO.Mes m : dto.meses()) {
            if (!m.mes().isBefore(YearMonth.now())) {
                throw new IllegalArgumentException("Solo se pueden corregir meses ya acabados");
            }
            historial.corregir(user, cuenta, m.mes().atEndOfMonth(), m.valor());
        }
        return getValores(clave, user);
    }

    @Override
    public GrupoResponse crearGrupo(GrupoDTO dto, UserEntity user) {
        GrupoCuentaEntity grupo = new GrupoCuentaEntity();
        grupo.setUser(user);
        grupo.setNombre(dto.nombre().strip());
        grupo.setDeDeudas(dto.deDeudas());
        return respuesta(grupoRepository.save(grupo));
    }

    @Override
    public GrupoResponse renombrarGrupo(Long id, GrupoDTO dto, UserEntity user) {
        GrupoCuentaEntity grupo = grupo(id, user);
        grupo.setNombre(dto.nombre().strip());
        return respuesta(grupoRepository.save(grupo));
    }

    @Override
    @Transactional
    public void borrarGrupo(Long id, UserEntity user) {
        grupoRepository.delete(grupo(id, user));
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private static GrupoResponse respuesta(GrupoCuentaEntity g) {
        return new GrupoResponse("g-" + g.getId(), g.getId(), g.getNombre(), g.isDeDeudas());
    }

    private GrupoCuentaEntity grupo(Long id, UserEntity user) {
        GrupoCuentaEntity grupo = grupoRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Grupo no encontrado con id " + id));
        if (!grupo.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a este grupo");
        }
        return grupo;
    }

    private GrupoCuentaEntity grupoPara(Long id, boolean deuda, UserEntity user) {
        if (id == 0) {
            return null;
        }
        GrupoCuentaEntity grupo = grupo(id, user);
        if (grupo.isDeDeudas() != deuda) {
            throw new IllegalArgumentException(deuda
                    ? "Ese grupo es de cuentas, no de deudas" : "Ese grupo es de deudas, no de cuentas");
        }
        return grupo;
    }

    private CuentaEntity cuenta(String clave, UserEntity user) {
        if (!clave.startsWith("c-")) {
            throw new EntityNotFoundException("No existe la cuenta " + clave);
        }
        return cuentaService.getCuenta(id(clave), user);
    }

    /** Null para las posiciones sin cuenta. */
    private CuentaEntity cuentaDeInversion(String clave, UserEntity user) {
        if (SIN_CUENTA.equals(clave)) {
            return null;
        }
        CuentaEntity cuenta = cuenta(clave, user);
        if (!cuenta.esDeInversion()) {
            throw new IllegalArgumentException("Solo se corrige el valor de las cuentas de inversión");
        }
        return cuenta;
    }

    private static Long id(String clave) {
        try {
            return Long.valueOf(clave.substring(2));
        } catch (NumberFormatException e) {
            throw new EntityNotFoundException("No existe la cuenta " + clave);
        }
    }
}
