package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.inversion.ActualizarInversionDTO;
import com.example.finanzas.dto.inversion.ClasificacionDTO;
import com.example.finanzas.dto.inversion.CuentaInversionResponse;
import com.example.finanzas.dto.inversion.DistribucionCategoriaResponse;
import com.example.finanzas.dto.inversion.EvolucionRendimientoResponse;
import com.example.finanzas.dto.inversion.InversionDTO;
import com.example.finanzas.dto.inversion.OperacionInversionDTO;
import com.example.finanzas.dto.inversion.OperacionInversionDTO.Tipo;
import com.example.finanzas.dto.inversion.PreciosResponse;
import com.example.finanzas.dto.inversion.RendimientoMesResponse;
import com.example.finanzas.dto.inversion.RendimientoResponse;
import com.example.finanzas.dto.inversion.RepartirInversionDTO;
import com.example.finanzas.dto.inversion.ResumenInversionResponse;
import com.example.finanzas.dto.inversion.RetiradaDTO;
import com.example.finanzas.dto.inversion.VariacionesResponse;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.InversionOperacionEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.InversionService;
import com.example.finanzas.service.PatrimonioService;
import com.example.finanzas.service.impl.EodhdPrecios.Cotizacion;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Posiciones de inversión y cuentas de inversión.
 *
 * <p>Modelo de dinero: una cuenta de inversión es una {@link CuentaEntity} de
 * tipo INVERSION cuyo saldo es el <b>efectivo sin invertir</b>. El dinero entra
 * con transferencias desde cuentas corrientes. Aportar a una posición "desde
 * efectivo" genera un movimiento INVERSION negativo en la cuenta (el efectivo
 * baja y la posición sube); retirar desde una posición genera un movimiento
 * INVERSION positivo (venta: la posición baja y el efectivo sube) seguido de
 * una transferencia a la cuenta destino. Así el patrimonio total no cambia por
 * mover dinero entre efectivo y posiciones.
 *
 * <p>Valor: una posición con cantidad vale siempre cantidad × precio; sin ella,
 * lo que escribió el usuario. Quien cambie una de las dos cosas revalora.
 */
@Service
@RequiredArgsConstructor
public class InversionServiceImpl implements InversionService {

    private final InversionRepository repository;
    private final CategoriaRepository categoriaRepository;
    private final TransaccionRepository transaccionRepository;
    private final CuentaService cuentaService;
    private final HistorialInversiones historial;
    private final HistorialPrecios precios;
    private final RendimientoInversiones rendimiento;
    private final PreciosAutomaticos automaticos;

    /** Decimales de la cantidad en la base de datos. */
    private static final int DECIMALES_CANTIDAD = 10;
    /** Las fichas de los fondos redondean cada parte y pueden pasarse de 100. */
    private static final BigDecimal SUMA_MAXIMA = BigDecimal.valueOf(105);

    public InversionEntity getInversionById(Long id, UserEntity user){
        InversionEntity inversion = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Inversion no encontrada con id " + id));
        verificarPropiedad(inversion, user);
        return inversion;
    }

    public List<InversionEntity> getAllInversiones(UserEntity user){
        return repository.findByUserId(user.getId());
    }

    @Transactional
    public InversionEntity add(InversionDTO inversionDTO, UserEntity user){
        InversionEntity inversion = new InversionEntity();
        inversion.setUser(user);
        inversion.setCategoria(resolverCategoria(inversionDTO.categoriaId(), user));
        inversion.setNombre(limpiarNombre(inversionDTO.nombre()));
        inversion.setCapitalAportado(inversionDTO.capitalAportado());
        inversion.setCodigo(limpiarCodigo(inversionDTO.codigo()));
        if (Boolean.TRUE.equals(inversionDTO.precioAutomatico())) {
            Cotizacion cierre = automaticos.exigir(inversion.getCodigo(), user);
            exigirCantidadYPrecio(inversionDTO.cantidad(), cierre.cierre());
            inversion.setCantidad(inversionDTO.cantidad());
            inversion.setPrecio(cierre.cierre());
            inversion.setPrecioFecha(cierre.fecha());
            inversion.setPrecioAutomatico(true);
            inversion.valorarPorPrecio();
        } else if (inversionDTO.cantidad() != null || inversionDTO.precio() != null) {
            exigirCantidadYPrecio(inversionDTO.cantidad(), inversionDTO.precio());
            inversion.setCantidad(inversionDTO.cantidad());
            inversion.setPrecio(inversionDTO.precio());
            inversion.setPrecioFecha(LocalDate.now());
            inversion.valorarPorPrecio();
        } else if (inversionDTO.capitalTotal() == null) {
            throw new IllegalArgumentException("Indica el valor actual o la cantidad y el precio");
        } else {
            inversion.setCapitalTotal(inversionDTO.capitalTotal());
            inversion.setNoCotiza(Boolean.TRUE.equals(inversionDTO.noCotiza()));
        }

        CuentaEntity cuenta = inversionDTO.cuentaId() != null
                ? cargarCuentaAbierta(inversionDTO.cuentaId(), user)
                : null;
        inversion.setCuenta(cuenta);

        if (cuenta != null && Boolean.TRUE.equals(inversionDTO.desdeEfectivo())) {
            exigirEfectivo(cuenta, inversionDTO.capitalAportado());
            InversionEntity guardada = guardarNueva(inversion);
            InversionOperacionEntity operacion = operacion(Tipo.COMPRA, guardada, fechaOHoy(inversionDTO.fecha()),
                    inversionDTO.capitalAportado());
            // El precio al que se compró no se ha dicho: el que hay es el de hoy.
            operacion.setCantidad(guardada.getCantidad());
            operacion.setTransaccion(registrarApunte(user, cuenta, guardada, inversionDTO.capitalAportado().negate(),
                    "Aportación a " + guardada.getNombreVisible(), operacion.getFecha()));
            historial.registrarOperacion(operacion, guardada);
            historial.desplazar(user, cuenta, inversionDTO.fecha(), inversionDTO.capitalAportado());
            historial.registrarHoy(user);
            return guardada;
        }
        InversionEntity guardada = guardarNueva(inversion);
        // Ya lo tenía: que aparezca aquí no es ganancia.
        historial.apuntarEntrada(user, cuenta, guardada.getCapitalTotal());
        historial.registrarHoy(user);
        return guardada;
    }

    private InversionEntity guardarNueva(InversionEntity inversion) {
        InversionEntity guardada = repository.save(inversion);
        if (guardada.tieneCantidad()) {
            precios.apuntar(guardada, guardada.getPrecioFecha(), guardada.getPrecio());
        }
        return guardada;
    }

    @Transactional
    public InversionEntity actualizar(Long id, ActualizarInversionDTO dto, UserEntity user){
        InversionEntity inversion = getInversionById(id, user);

        if (Stream.of(dto.aportacion(), dto.valorActual(), dto.nombre(), dto.categoriaId(), dto.codigo(),
                dto.cantidad(), dto.precio(), dto.noCotiza(), dto.precioAutomatico()).allMatch(Objects::isNull)) {
            throw new IllegalArgumentException("No has indicado ningún cambio");
        }

        if (dto.nombre() != null) {
            inversion.setNombre(limpiarNombre(dto.nombre()));
        }
        if (dto.categoriaId() != null) {
            inversion.setCategoria(resolverCategoria(dto.categoriaId(), user));
        }
        boolean otroCodigo = dto.codigo() != null && !Objects.equals(limpiarCodigo(dto.codigo()), inversion.getCodigo());
        if (dto.codigo() != null) {
            inversion.setCodigo(limpiarCodigo(dto.codigo()));
        }

        // 1) Nueva aportación: suma al capital aportado y al total.
        if (dto.aportacion() != null && dto.aportacion().signum() > 0) {
            if (inversion.tieneCantidad()) {
                throw new IllegalArgumentException("Esta posición tiene cantidad: apúntalo como una compra");
            }
            InversionOperacionEntity operacion = operacion(Tipo.COMPRA, inversion, fechaOHoy(dto.fecha()), dto.aportacion());
            poner(inversion, operacion, Boolean.TRUE.equals(dto.desdeEfectivo()), user);
            inversion.setCapitalTotal(inversion.getCapitalTotal().add(dto.aportacion()));
        }

        // 2) Cómo se valora: cantidad × precio, o un valor escrito a mano.
        BigDecimal cantidadAntes = inversion.getCantidad();
        boolean sigueAutomatica = inversion.isPrecioAutomatico() && otroCodigo && dto.precioAutomatico() == null
                && dto.precio() == null && dto.valorActual() == null && !Boolean.TRUE.equals(dto.noCotiza());
        if (Boolean.TRUE.equals(dto.precioAutomatico()) || sigueAutomatica) {
            valorarConCierre(inversion, dto, user);
        } else {
            if (Boolean.FALSE.equals(dto.precioAutomatico()) || dto.precio() != null || Boolean.TRUE.equals(dto.noCotiza())) {
                inversion.setPrecioAutomatico(false);
            }
            valorar(inversion, dto);
        }
        if (cantidadAntes != null && inversion.tieneCantidad()) {
            // Corregir las unidades no es ganar ni perder; cambiar el precio, sí.
            historial.apuntarEntrada(user, inversion.getCuenta(), inversion.getCantidad().subtract(cantidadAntes)
                    .multiply(inversion.getPrecio()).setScale(2, RoundingMode.HALF_UP));
        }
        return guardarYApuntar(inversion, user);
    }

    /** Precio automático: manda el último cierre, aunque hubiera uno a mano más reciente. */
    private void valorarConCierre(InversionEntity inversion, ActualizarInversionDTO dto, UserEntity user) {
        if (dto.precio() != null || dto.valorActual() != null || Boolean.TRUE.equals(dto.noCotiza())) {
            throw new IllegalArgumentException("Con el precio automático solo se indica la cantidad");
        }
        Cotizacion cierre = automaticos.exigir(inversion.getCodigo(), user);
        BigDecimal cantidad = dto.cantidad() != null ? dto.cantidad() : inversion.getCantidad();
        exigirCantidadYPrecio(cantidad, cierre.cierre());
        inversion.setCantidad(cantidad);
        inversion.setNoCotiza(false);
        inversion.setPrecioAutomatico(true);
        precios.sustituir(inversion, cierre.fecha(), cierre.cierre());
        inversion.valorarPorPrecio();
    }

    private void valorar(InversionEntity inversion, ActualizarInversionDTO dto) {
        boolean conPrecio = dto.cantidad() != null || dto.precio() != null;
        boolean noCotiza = Boolean.TRUE.equals(dto.noCotiza());
        if (conPrecio) {
            if (noCotiza || dto.valorActual() != null) {
                throw new IllegalArgumentException("Indica la cantidad y el precio, o el valor, pero no las dos cosas");
            }
            BigDecimal cantidad = dto.cantidad() != null ? dto.cantidad() : inversion.getCantidad();
            BigDecimal precio = dto.precio() != null ? dto.precio() : inversion.getPrecio();
            exigirCantidadYPrecio(cantidad, precio);
            inversion.setCantidad(cantidad);
            inversion.setNoCotiza(false);
            if (dto.precio() != null) {
                precios.apuntar(inversion, LocalDate.now(), precio);
            }
            inversion.valorarPorPrecio();
            return;
        }
        if (noCotiza && inversion.tieneCantidad()) {
            inversion.setCantidad(null);
            inversion.setPrecio(null);
            inversion.setPrecioFecha(null);
            precios.borrar(inversion);
        }
        if (dto.noCotiza() != null) {
            inversion.setNoCotiza(noCotiza);
        }
        if (dto.valorActual() != null) {
            if (inversion.tieneCantidad()) {
                throw new IllegalArgumentException("El valor de esta posición sale de su cantidad y su precio");
            }
            inversion.setCapitalTotal(dto.valorActual());
        }
    }

    /** Una operación de hoy o del día que fue: por unidades si la posición tiene cantidad; si no, por importe. */
    private static InversionOperacionEntity operacion(Tipo tipo, InversionEntity inversion, LocalDate fecha,
                                                      BigDecimal importe) {
        boolean compra = tipo == Tipo.COMPRA;
        InversionOperacionEntity operacion = new InversionOperacionEntity();
        operacion.setTipo(inversion.tieneCantidad()
                ? (compra ? InversionOperacionEntity.Tipo.COMPRA : InversionOperacionEntity.Tipo.VENTA)
                : (compra ? InversionOperacionEntity.Tipo.APORTACION : InversionOperacionEntity.Tipo.RETIRADA));
        operacion.setFecha(fecha);
        operacion.setImporte(importe);
        return operacion;
    }

    private static BigDecimal gastos(InversionOperacionEntity operacion) {
        return Stream.of(operacion.getComision(), operacion.getImpuestos())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Suma al aportado lo que ha costado, con sus gastos, y, si sale del efectivo
     * de la cuenta, registra el movimiento.
     */
    private void poner(InversionEntity inversion, InversionOperacionEntity operacion, boolean desdeEfectivo,
                       UserEntity user) {
        BigDecimal coste = operacion.getImporte().add(gastos(operacion));
        if (inversion.getCuenta() != null && desdeEfectivo) {
            CuentaEntity cuenta = cuentaService.getCuenta(inversion.getCuenta().getId(), user);
            exigirEfectivo(cuenta, coste);
            operacion.setTransaccion(registrarApunte(user, cuenta, inversion, coste.negate(),
                    (inversion.tieneCantidad() ? "Compra de " : "Aportación a ") + inversion.getNombreVisible(),
                    operacion.getFecha()));
        }
        // En el histórico, el dinero está en la posición desde ese día.
        historial.desplazar(user, inversion.getCuenta(), operacion.getFecha(), operacion.getImporte());
        inversion.setCapitalAportado(inversion.getCapitalAportado().add(coste));
        historial.registrarOperacion(operacion, inversion);
    }

    /**
     * Vender baja el aportado en la misma proporción que lo vendido: así la
     * rentabilidad (%) de lo que queda no cambia por vender una parte. Devuelve lo que baja.
     */
    private static BigDecimal quitarAportado(InversionEntity inversion, BigDecimal parte, BigDecimal total) {
        BigDecimal proporcion = parte.divide(total, 10, RoundingMode.HALF_UP);
        BigDecimal baja = inversion.getCapitalAportado().multiply(proporcion).setScale(2, RoundingMode.HALF_UP);
        inversion.setCapitalAportado(inversion.getCapitalAportado().subtract(baja));
        return baja;
    }

    @Transactional
    public Optional<InversionEntity> operar(Long id, OperacionInversionDTO dto, UserEntity user) {
        InversionEntity inversion = getInversionById(id, user);
        LocalDate fecha = fechaOHoy(dto.fecha());
        if (fecha.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha no puede ser futura");
        }
        boolean conCantidad = inversion.tieneCantidad();
        if (conCantidad) {
            exigirCantidadYPrecio(dto.cantidad(), dto.precio());
        } else if (dto.importe() == null) {
            throw new IllegalArgumentException("Indica el importe");
        }
        BigDecimal importe = conCantidad
                ? dto.cantidad().multiply(dto.precio()).setScale(2, RoundingMode.HALF_UP)
                : dto.importe();
        if (importe.signum() == 0) {
            throw new IllegalArgumentException("El importe de la operación no llega a un céntimo");
        }

        InversionOperacionEntity operacion = operacion(dto.tipo(), inversion, fecha, importe);
        operacion.setCantidad(conCantidad ? dto.cantidad() : null);
        operacion.setPrecio(conCantidad ? dto.precio() : null);
        operacion.setComision(dto.comision());
        operacion.setImpuestos(dto.impuestos());

        boolean queda = true;
        if (dto.tipo() == Tipo.COMPRA) {
            poner(inversion, operacion, !Boolean.FALSE.equals(dto.desdeEfectivo()), user);
            if (conCantidad) {
                inversion.setCantidad(inversion.getCantidad().add(dto.cantidad()));
            } else {
                inversion.setCapitalTotal(inversion.getCapitalTotal().add(importe));
            }
        } else {
            BigDecimal hay = conCantidad ? inversion.getCantidad() : inversion.getCapitalTotal();
            BigDecimal parte = conCantidad ? dto.cantidad() : importe;
            if (parte.compareTo(hay) > 0) {
                throw new IllegalArgumentException(conCantidad
                        ? "Solo tienes " + hay.stripTrailingZeros().toPlainString()
                        : "Esta posición vale " + hay.setScale(2, RoundingMode.HALF_UP));
            }
            BigDecimal cobrado = importe.subtract(gastos(operacion));
            if (cobrado.signum() <= 0) {
                throw new IllegalArgumentException("La comisión y los impuestos no pueden llegar al importe de la venta");
            }
            operacion.setAportadoBaja(quitarAportado(inversion, parte, hay));
            queda = parte.compareTo(hay) < 0;
            if (conCantidad) {
                inversion.setCantidad(hay.subtract(parte));
            } else {
                inversion.setCapitalTotal(hay.subtract(parte));
            }
            if (inversion.getCuenta() != null) {
                CuentaEntity cuenta = cuentaService.getCuenta(inversion.getCuenta().getId(), user);
                operacion.setTransaccion(registrarApunte(user, cuenta, inversion, cobrado,
                        "Venta de " + inversion.getNombreVisible(), fecha));
            }
            historial.desplazar(user, inversion.getCuenta(), fecha, importe.negate());
            historial.registrarOperacion(operacion, inversion);
        }
        if (!queda) {
            precios.borrar(inversion);
            repository.delete(inversion);
            historial.registrarHoy(user);
            return Optional.empty();
        }
        if (conCantidad) {
            // Con precio automático vale el último cierre, no lo que se pagó.
            if (!inversion.isPrecioAutomatico()) {
                precios.apuntarSiFalta(inversion, fecha, dto.precio());
            }
            inversion.valorarPorPrecio();
        }
        return Optional.of(guardarYApuntar(inversion, user));
    }

    public VariacionesResponse getVariaciones(PatrimonioService.Rango rango, Set<Long> cuentas, UserEntity user) {
        List<InversionEntity> posiciones = getAllInversiones(user).stream()
                .filter(i -> cuentas.isEmpty() || cuentas.contains(HistorialInversiones.clave(i.getCuenta())))
                .toList();
        return precios.variaciones(user, posiciones, inicio(rango));
    }

    public PreciosResponse getPrecios(Long id, PatrimonioService.Rango rango, UserEntity user) {
        return precios.serie(getInversionById(id, user), inicio(rango));
    }

    private static LocalDate inicio(PatrimonioService.Rango rango) {
        LocalDate hoy = LocalDate.now();
        // No hay «desde el principio»: como mucho, cinco años.
        return PatrimonioServiceImpl.inicio(rango, hoy.minusYears(5), hoy);
    }

    @Transactional
    public InversionEntity asignarCuenta(Long id, Long cuentaId, UserEntity user) {
        InversionEntity inversion = getInversionById(id, user);
        CuentaEntity de = inversion.getCuenta();
        CuentaEntity a = cuentaId != null ? cargarCuentaAbierta(cuentaId, user) : null;
        if (!HistorialInversiones.clave(de).equals(HistorialInversiones.clave(a))) {
            historial.apuntarEntrada(user, de, inversion.getCapitalTotal().negate());
            historial.apuntarEntrada(user, a, inversion.getCapitalTotal());
        }
        inversion.setCuenta(a);
        return guardarYApuntar(inversion, user);
    }

    /**
     * Reparte la posición entre cuentas y/o activos (p. ej. "Acciones" que en
     * realidad son Apple en un broker y Microsoft en otro). Cada tramo se lleva
     * su parte del valor actual, la parte proporcional del aportado y,
     * opcionalmente, su propio activo. Si en la cuenta destino ya existe ese
     * activo (misma categoría), la parte se suma a esa posición en vez de crear
     * otra. Si se reparte todo, la original pasa a ser el último tramo (o se
     * borra si todo se sumó a posiciones existentes); si no, se queda con el
     * resto en su cuenta y activo actuales. No mueve efectivo.
     * Con cantidad es un solo activo: se reparten sus unidades, pero no se separa en otros.
     */
    @Transactional
    public List<InversionEntity> repartir(Long id, RepartirInversionDTO dto, UserEntity user) {
        InversionEntity original = getInversionById(id, user);
        CuentaEntity cuentaAntes = original.getCuenta();
        Map<Long, BigDecimal> valorAntes = historial.valorPorCuenta(user);
        BigDecimal total = original.getCapitalTotal();
        BigDecimal aportado = original.getCapitalAportado();
        if (total == null || total.signum() <= 0) {
            throw new IllegalArgumentException("Solo se puede repartir una posición con valor mayor que cero");
        }

        List<RepartirInversionDTO.Tramo> tramos = dto.tramos();
        Map<Long, CuentaEntity> cargadas = new HashMap<>();
        BigDecimal suma = BigDecimal.ZERO;
        List<CuentaEntity> cuentas = new ArrayList<>();
        for (RepartirInversionDTO.Tramo tramo : tramos) {
            cuentas.add(cargadas.computeIfAbsent(tramo.cuentaId(), cid -> cargarCuentaAbierta(cid, user)));
            suma = suma.add(tramo.importe());
        }
        if (suma.compareTo(total) > 0) {
            throw new IllegalArgumentException("El reparto (" + suma.setScale(2, RoundingMode.HALF_UP)
                    + ") supera el valor de la posición (" + total.setScale(2, RoundingMode.HALF_UP) + ")");
        }

        boolean completo = suma.compareTo(total) == 0;
        BigDecimal restoTotal = total;
        BigDecimal restoAportado = aportado;
        List<InversionEntity> resultado = new ArrayList<>();
        boolean originalMovida = false;
        // Partes que coinciden con la propia original (misma cuenta y activo): se quedan en ella.
        BigDecimal quedaTotal = BigDecimal.ZERO;
        BigDecimal quedaAportado = BigDecimal.ZERO;
        // Unidades sin repartir: el resto se calcula restando, para no perder ninguna.
        boolean conCantidad = original.tieneCantidad();
        BigDecimal restoCantidad = conCantidad ? original.getCantidad() : BigDecimal.ZERO;
        BigDecimal quedaCantidad = BigDecimal.ZERO;

        // Posiciones de la misma categoría a las que se puede traspasar: si ya
        // existe ese activo en esa cuenta, la parte se suma a ella (sin duplicar).
        List<InversionEntity> destinos = getAllInversiones(user).stream()
                .filter(i -> !i.getId().equals(original.getId()))
                .filter(i -> i.getCategoria().getId().equals(original.getCategoria().getId()))
                .filter(i -> i.getCuenta() != null)
                .collect(Collectors.toCollection(ArrayList::new));

        for (int i = 0; i < tramos.size(); i++) {
            RepartirInversionDTO.Tramo tramo = tramos.get(i);
            CuentaEntity cuenta = cuentas.get(i);
            String nombre = nombreTramo(tramo, original);
            if (conCantidad
                    && !claveActivo(nombre, original).equals(claveActivo(original.getNombre(), original))) {
                throw new IllegalArgumentException(
                        "Una posición con cantidad se puede repartir entre cuentas, pero no en otros activos");
            }
            boolean ultimoCompleto = completo && i == tramos.size() - 1;

            // La última parte de un reparto completo se lleva el resto exacto (sin redondeos).
            BigDecimal importe = ultimoCompleto ? restoTotal : tramo.importe();
            BigDecimal aportadoTramo = ultimoCompleto ? restoAportado.max(BigDecimal.ZERO)
                    : aportado.multiply(importe).divide(total, 2, RoundingMode.HALF_UP)
                            .min(restoAportado.max(BigDecimal.ZERO));

            BigDecimal cantidad = !conCantidad ? BigDecimal.ZERO : ultimoCompleto ? restoCantidad
                    : unidades(importe, original.getPrecio()).min(restoCantidad);

            // Mismo activo y misma cuenta que la original: esa parte simplemente se queda.
            boolean mismaCuenta = original.getCuenta() != null
                    && original.getCuenta().getId().equals(cuenta.getId());
            if (mismaCuenta && claveActivo(nombre, original).equals(claveActivo(original.getNombre(), original))) {
                quedaTotal = quedaTotal.add(importe);
                quedaAportado = quedaAportado.add(aportadoTramo);
                quedaCantidad = quedaCantidad.add(cantidad);
                restoCantidad = restoCantidad.subtract(cantidad);
                restoTotal = restoTotal.subtract(importe);
                restoAportado = restoAportado.subtract(aportadoTramo);
                continue;
            }

            InversionEntity destino = destinos.stream()
                    .filter(d -> d.getCuenta().getId().equals(cuenta.getId()))
                    .filter(d -> claveActivo(d.getNombre(), d).equals(claveActivo(nombre, original)))
                    .findFirst()
                    .orElse(null);

            if (destino != null) {
                if (destino.tieneCantidad() != conCantidad) {
                    throw new IllegalArgumentException("«" + destino.getNombreVisible() + "» ya está en "
                            + cuenta.getNombreCuenta() + " y solo una de las dos tiene cantidad: complétala antes");
                }
                if (conCantidad) {
                    // Mismo activo: pasan unidades y manda el precio más reciente de los dos.
                    destino.setCantidad(destino.getCantidad().add(cantidad));
                    if (original.getPrecioFecha().isAfter(destino.getPrecioFecha())) {
                        precios.apuntar(destino, original.getPrecioFecha(), original.getPrecio());
                    }
                    destino.valorarPorPrecio();
                } else {
                    destino.setCapitalTotal(destino.getCapitalTotal().add(importe));
                }
                destino.setCapitalAportado(destino.getCapitalAportado().add(aportadoTramo));
                resultado.add(repository.save(destino));
            } else if (ultimoCompleto && quedaTotal.signum() == 0) {
                // La original pasa a ser esta parte (conserva su id).
                original.setCuenta(cuenta);
                if (!claveActivo(nombre, original).equals(claveActivo(original.getNombre(), original))) {
                    original.setCodigo(null);
                    original.setDivisa(null);
                    original.getZonas().clear();
                    original.getSectores().clear();
                }
                original.setNombre(nombre);
                originalMovida = true;
                break;
            } else {
                InversionEntity parte = new InversionEntity();
                parte.setUser(user);
                parte.setCategoria(original.getCategoria());
                parte.setNombre(nombre);
                parte.setCuenta(cuenta);
                parte.setCapitalTotal(importe);
                parte.setCapitalAportado(aportadoTramo);
                parte.setNoCotiza(original.isNoCotiza());
                if (claveActivo(nombre, original).equals(claveActivo(original.getNombre(), original))) {
                    parte.setCodigo(original.getCodigo());
                    parte.setDivisa(original.getDivisa());
                    parte.setZonas(new HashMap<>(original.getZonas()));
                    parte.setSectores(new HashMap<>(original.getSectores()));
                }
                if (conCantidad) {
                    parte.setCantidad(cantidad);
                    parte.setPrecio(original.getPrecio());
                    parte.setPrecioFecha(original.getPrecioFecha());
                    parte.setPrecioAutomatico(original.isPrecioAutomatico());
                }
                InversionEntity guardada = repository.save(parte);
                precios.copiar(original, guardada);
                destinos.add(guardada);
                resultado.add(guardada);
            }
            restoTotal = restoTotal.subtract(importe);
            restoAportado = restoAportado.subtract(aportadoTramo);
            restoCantidad = restoCantidad.subtract(cantidad);
        }

        restoTotal = restoTotal.add(quedaTotal);
        restoAportado = restoAportado.add(quedaAportado);
        if (!originalMovida && restoTotal.signum() == 0) {
            // Todo se ha sumado a posiciones existentes: la original queda vacía.
            precios.borrar(original);
            repository.delete(original);
            apuntarReparto(user, valorAntes, cuentaAntes, cargadas.values());
            return resultado;
        }
        original.setCapitalTotal(restoTotal);
        if (conCantidad) {
            original.setCantidad(restoCantidad.add(quedaCantidad));
        }
        original.setCapitalAportado(restoAportado.max(BigDecimal.ZERO));
        resultado.add(repository.save(original));
        apuntarReparto(user, valorAntes, cuentaAntes, cargadas.values());
        return resultado;
    }

    private void apuntarReparto(UserEntity user, Map<Long, BigDecimal> antes, CuentaEntity original,
                                Collection<CuentaEntity> destinos) {
        List<CuentaEntity> todas = new ArrayList<>(destinos);
        todas.add(original);
        historial.apuntarCambio(user, antes, todas.toArray(CuentaEntity[]::new));
        historial.registrarHoy(user);
    }

    /** Clave para comparar activos: su nombre o, sin él, el de la categoría (sin mayúsculas). */
    private static String claveActivo(String nombre, InversionEntity ref) {
        String n = limpiarNombre(nombre);
        if (n == null) {
            n = ref.getCategoria() != null ? ref.getCategoria().getNombreCategoria() : "";
        }
        return n.trim().toLowerCase();
    }

    /**
     * Borra la posición. Los movimientos de efectivo que generó (aportaciones,
     * ventas) se conservan: el dinero se movió de verdad y borrarlos alteraría
     * el efectivo de la cuenta.
     */
    @Transactional
    public void remove(Long id, UserEntity user) {
        InversionEntity inversion = getInversionById(id, user);
        historial.apuntarEntrada(user, inversion.getCuenta(), inversion.getCapitalTotal().negate());
        repository.delete(inversion);
        historial.registrarHoy(user);
    }

    // ── Divisa, zona y sector ───────────────────────────────────────────────

    @Transactional
    public InversionEntity clasificar(Long id, ClasificacionDTO dto, UserEntity user) {
        InversionEntity inversion = getInversionById(id, user);
        inversion.setDivisa(dto.divisa());
        reemplazar(inversion.getZonas(), dto.zonas(), "Las zonas");
        reemplazar(inversion.getSectores(), dto.sectores(), "Los sectores");
        return repository.save(inversion);
    }

    /** Un 0 es lo mismo que no indicarlo. Se guarda lo que diga la ficha; el front lo enseña sobre 100. */
    private static <K> void reemplazar(Map<K, BigDecimal> guardado, Map<K, BigDecimal> nuevo, String que) {
        Map<K, BigDecimal> limpio = new HashMap<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (Map.Entry<K, BigDecimal> e : (nuevo == null ? Map.<K, BigDecimal>of() : nuevo).entrySet()) {
            BigDecimal parte = e.getValue() == null ? BigDecimal.ZERO : e.getValue().setScale(2, RoundingMode.HALF_UP);
            if (parte.signum() < 0) {
                throw new IllegalArgumentException("Un porcentaje no puede ser negativo");
            }
            if (parte.signum() > 0) {
                limpio.put(e.getKey(), parte);
                suma = suma.add(parte);
            }
        }
        if (suma.compareTo(SUMA_MAXIMA) > 0) {
            throw new IllegalArgumentException(que + " suman " + suma.stripTrailingZeros().toPlainString()
                    + " %: tienen que sumar 100");
        }
        guardado.keySet().retainAll(limpio.keySet());
        guardado.putAll(limpio);
    }

    // ── Rendimiento ─────────────────────────────────────────────────────────

    public RendimientoResponse getRendimiento(Set<Long> cuentas, Integer anio, UserEntity user) {
        return rendimiento.calcular(user, cuentas, anio);
    }

    public EvolucionRendimientoResponse getEvolucionRendimiento(PatrimonioService.Rango rango, Set<Long> cuentas,
                                                                UserEntity user) {
        return rendimiento.evolucion(user, cuentas, inicio(rango));
    }

    // ── Cuentas de inversión ────────────────────────────────────────────────

    public List<CuentaInversionResponse> getCuentasInversion(UserEntity user) {
        List<CuentaEntity> cuentas = cuentaService.getAllCuentas(user).stream()
                .filter(c -> c.esDeInversion() && c.getCerradaEl() == null)
                .toList();
        Map<Long, List<InversionEntity>> porCuenta = getAllInversiones(user).stream()
                .filter(i -> i.getCuenta() != null)
                .collect(Collectors.groupingBy(i -> i.getCuenta().getId()));
        Map<Long, BigDecimal> rendimientos = rendimientos12mPorCuenta(user);

        return cuentas.stream()
                .map(c -> resumenCuenta(c, porCuenta.getOrDefault(c.getId(), List.of()),
                        rendimientos.getOrDefault(c.getId(), BigDecimal.ZERO)))
                .sorted(Comparator.comparing(CuentaInversionResponse::valorTotal).reversed())
                .toList();
    }

    public CuentaInversionResponse getCuentaInversion(Long cuentaId, UserEntity user) {
        CuentaEntity cuenta = cargarCuentaInversion(cuentaId, user);
        return resumenCuenta(cuenta, repository.findByCuentaId(cuentaId),
                rendimientos12mPorCuenta(user).getOrDefault(cuentaId, BigDecimal.ZERO));
    }

    public List<RendimientoMesResponse> getRendimientosMensuales(Long cuentaId, UserEntity user) {
        cargarCuentaInversion(cuentaId, user);
        LocalDate desde = inicioVentana12m();
        Map<String, BigDecimal> porMes = new HashMap<>();
        for (Object[] fila : transaccionRepository.ingresosMensualesDeCuenta(cuentaId, desde)) {
            porMes.put(fila[0] + "-" + fila[1], new BigDecimal(fila[2].toString()));
        }
        List<RendimientoMesResponse> serie = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            LocalDate mes = desde.plusMonths(i);
            serie.add(new RendimientoMesResponse(mes.getYear(), mes.getMonthValue(),
                    porMes.getOrDefault(mes.getYear() + "-" + mes.getMonthValue(), BigDecimal.ZERO)));
        }
        return serie;
    }

    /**
     * Retirada = (opcionalmente) venta de parte de una posición + transferencia
     * del importe a la cuenta destino. Todo o nada.
     */
    @Transactional
    public void retirar(Long cuentaId, RetiradaDTO dto, UserEntity user) {
        CuentaEntity cuenta = cargarCuentaInversion(cuentaId, user);
        if (dto.cuentaDestinoId().equals(cuentaId)) {
            throw new IllegalArgumentException("La cuenta de origen y la de destino no pueden ser la misma");
        }
        BigDecimal importe = dto.importe();

        if (dto.inversionId() != null) {
            InversionEntity inversion = getInversionById(dto.inversionId(), user);
            if (inversion.getCuenta() == null || !inversion.getCuenta().getId().equals(cuentaId)) {
                throw new IllegalArgumentException("La posición no pertenece a esta cuenta");
            }
            if (importe.compareTo(inversion.getCapitalTotal()) > 0) {
                throw new IllegalArgumentException("No puedes retirar más que el valor actual de la posición ("
                        + inversion.getCapitalTotal().setScale(2, RoundingMode.HALF_UP) + ")");
            }
            InversionOperacionEntity operacion = operacion(Tipo.VENTA, inversion, dto.fecha(), importe);
            operacion.setAportadoBaja(quitarAportado(inversion, importe, inversion.getCapitalTotal()));
            inversion.setCapitalTotal(inversion.getCapitalTotal().subtract(importe));
            if (inversion.tieneCantidad()) {
                // Se venden las unidades que hacen ese importe al precio que tiene.
                BigDecimal vendidas = inversion.getCapitalTotal().signum() == 0 ? inversion.getCantidad()
                        : unidades(importe, inversion.getPrecio());
                operacion.setCantidad(vendidas);
                operacion.setPrecio(inversion.getPrecio());
                inversion.setCantidad(inversion.getCantidad().subtract(vendidas));
                inversion.valorarPorPrecio();
            }
            repository.save(inversion);
            historial.desplazar(user, cuenta, dto.fecha(), importe.negate());
            historial.registrarHoy(user);
            operacion.setTransaccion(registrarApunte(user, cuenta, inversion, importe,
                    "Venta de " + inversion.getNombreVisible(), dto.fecha()));
            historial.registrarOperacion(operacion, inversion);
        } else {
            exigirEfectivo(cuenta, importe);
        }

        String descripcion = dto.descripcion() != null && !dto.descripcion().isBlank()
                ? dto.descripcion()
                : "Retirada de " + cuenta.getNombreCuenta();
        cuentaService.addTransaccionToCuenta(cuentaId, new TransaccionDTO(
                TipoMovimientoEnum.TRANSFERENCIA, null, dto.cuentaDestinoId(),
                importe, descripcion, dto.fecha()), user);
    }

    // ── Totales ─────────────────────────────────────────────────────────────

    public BigDecimal getImporteTotal(UserEntity user) {
        return getAllInversiones(user).stream()
                .map(InversionEntity::getCapitalTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getImporteEnPatrimonio(UserEntity user) {
        return enPatrimonio(user).stream()
                .map(InversionEntity::getCapitalTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Todas menos las que están en cuentas que el usuario ha sacado del patrimonio. */
    private List<InversionEntity> enPatrimonio(UserEntity user) {
        return getAllInversiones(user).stream()
                .filter(i -> i.getCuenta() == null || !i.getCuenta().isExcluida())
                .toList();
    }

    public BigDecimal getCapitalAportadoTotal(UserEntity user) {
        return getAllInversiones(user).stream()
                .map(InversionEntity::getCapitalAportado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getPlusvaliaTotal(UserEntity user) {
        return getAllInversiones(user).stream()
                .map(InversionEntity::getPlusvalia)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getPorcentajeTotal(UserEntity user) {
        BigDecimal aportado = getCapitalAportadoTotal(user);
        if (aportado.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return getPlusvaliaTotal(user)
                .divide(aportado, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    public ResumenInversionResponse getResumen(UserEntity user) {
        BigDecimal importeTotal = getImporteTotal(user);
        BigDecimal efectivo = cuentaService.getAllCuentas(user).stream()
                .filter(CuentaEntity::esDeInversion)
                .map(CuentaEntity::getSaldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rendimientos = rendimientos12mPorCuenta(user).values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResumenInversionResponse(
                importeTotal,
                getCapitalAportadoTotal(user),
                getPlusvaliaTotal(user),
                getPorcentajeTotal(user),
                efectivo,
                importeTotal.add(efectivo),
                rendimientos
        );
    }

    public List<DistribucionCategoriaResponse> getDistribucionPorCategoria(UserEntity user) {
        return distribucion(getAllInversiones(user));
    }

    public List<DistribucionCategoriaResponse> getDistribucionEnPatrimonio(UserEntity user) {
        return distribucion(enPatrimonio(user));
    }

    private static List<DistribucionCategoriaResponse> distribucion(List<InversionEntity> inversiones) {
        BigDecimal total = inversiones.stream()
                .map(InversionEntity::getCapitalTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return inversiones.stream()
                .collect(Collectors.groupingBy(inversion -> inversion.getCategoria().getId()))
                .values().stream()
                .map(inversionesCategoria -> {
                    CategoriaEntity categoria = inversionesCategoria.get(0).getCategoria();
                    BigDecimal capitalCategoria = inversionesCategoria.stream()
                            .map(InversionEntity::getCapitalTotal)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal porcentaje = total.signum() == 0
                            ? BigDecimal.ZERO
                            : capitalCategoria.divide(total, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
                    return new DistribucionCategoriaResponse(
                            categoria.getId(),
                            categoria.getNombreCategoria(),
                            categoria.getColor(),
                            capitalCategoria,
                            porcentaje
                    );
                })
                .sorted(Comparator.comparing(DistribucionCategoriaResponse::porcentaje).reversed())
                .toList();
    }

    // ── Apoyo ───────────────────────────────────────────────────────────────

    private InversionEntity guardarYApuntar(InversionEntity inversion, UserEntity user) {
        InversionEntity guardada = repository.save(inversion);
        historial.registrarHoy(user);
        return guardada;
    }

    private CuentaInversionResponse resumenCuenta(CuentaEntity cuenta, List<InversionEntity> posiciones,
                                                  BigDecimal rendimientos12m) {
        BigDecimal aportado = posiciones.stream().map(InversionEntity::getCapitalAportado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal valor = posiciones.stream().map(InversionEntity::getCapitalTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal plusvalia = valor.subtract(aportado);
        BigDecimal pct = aportado.signum() == 0 ? BigDecimal.ZERO
                : plusvalia.divide(aportado, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
        BigDecimal efectivo = cuenta.getSaldo();
        CuentaEntity vinculada = cuenta.getCuentaVinculada();
        return new CuentaInversionResponse(
                cuenta.getId(),
                cuenta.getNombreCuenta(),
                cuenta.getPlataforma(),
                cuenta.getColor(),
                vinculada != null ? vinculada.getId() : null,
                vinculada != null ? vinculada.getNombreCuenta() : null,
                cuenta.getSaldoInicial(),
                efectivo,
                aportado,
                valor,
                efectivo.add(valor),
                plusvalia,
                pct,
                rendimientos12m,
                posiciones.size()
        );
    }

    /** Primer día del mes de hace 11 meses: ventana de 12 meses con el actual incluido. */
    private static LocalDate inicioVentana12m() {
        return LocalDate.now().withDayOfMonth(1).minusMonths(11);
    }

    private Map<Long, BigDecimal> rendimientos12mPorCuenta(UserEntity user) {
        Map<Long, BigDecimal> mapa = new HashMap<>();
        for (Object[] fila : transaccionRepository.ingresosCuentasInversionDesde(user.getId(), inicioVentana12m())) {
            mapa.put(((Number) fila[0]).longValue(), new BigDecimal(fila[1].toString()));
        }
        return mapa;
    }

    /** Carga la cuenta (con saldo calculado), comprueba propiedad y que sea de inversión. */
    private CuentaEntity cargarCuentaInversion(Long cuentaId, UserEntity user) {
        CuentaEntity cuenta = cuentaService.getCuenta(cuentaId, user);
        if (!cuenta.esDeInversion()) {
            throw new IllegalArgumentException("La cuenta \"" + cuenta.getNombreCuenta() + "\" no es de inversión");
        }
        return cuenta;
    }

    /** Una cuenta cerrada no admite posiciones nuevas. */
    private CuentaEntity cargarCuentaAbierta(Long cuentaId, UserEntity user) {
        CuentaEntity cuenta = cargarCuentaInversion(cuentaId, user);
        if (cuenta.getCerradaEl() != null) {
            throw new IllegalStateException("La cuenta " + cuenta.getNombreCuenta() + " está cerrada");
        }
        return cuenta;
    }

    private static void exigirEfectivo(CuentaEntity cuenta, BigDecimal importe) {
        if (cuenta.getSaldo().compareTo(importe) < 0) {
            throw new IllegalArgumentException("No hay suficiente efectivo en " + cuenta.getNombreCuenta()
                    + " (disponible: " + cuenta.getSaldo().setScale(2, RoundingMode.HALF_UP) + ")");
        }
    }

    /** Las unidades que valen ese importe exacto a ese precio. */
    private static BigDecimal unidades(BigDecimal importe, BigDecimal precio) {
        return importe.divide(precio, DECIMALES_CANTIDAD, RoundingMode.HALF_UP);
    }

    private static void exigirCantidadYPrecio(BigDecimal cantidad, BigDecimal precio) {
        if (cantidad == null || precio == null) {
            throw new IllegalArgumentException("Indica la cantidad y el precio de una unidad");
        }
    }

    private static LocalDate fechaOHoy(LocalDate fecha) {
        return fecha != null ? fecha : LocalDate.now();
    }

    /** Movimiento de efectivo ligado a una posición (tipo INVERSION, categoría de la posición). */
    private TransaccionEntity registrarApunte(UserEntity user, CuentaEntity cuenta, InversionEntity inversion,
                                 BigDecimal importeConSigno, String descripcion, LocalDate fecha) {
        TransaccionEntity apunte = new TransaccionEntity();
        apunte.setUser(user);
        apunte.setCuenta(cuenta);
        apunte.setTipoMovimiento(TipoMovimientoEnum.INVERSION);
        apunte.setCategoria(inversion.getCategoria());
        apunte.setImporte(importeConSigno);
        apunte.setDescripcion(descripcion);
        apunte.setFechaTransaccion(fecha);
        return transaccionRepository.save(apunte);
    }

    /** Activo de un tramo del reparto: el indicado o, si viene vacío, el de la original. */
    private static String nombreTramo(RepartirInversionDTO.Tramo tramo, InversionEntity original) {
        String nombre = limpiarNombre(tramo.nombre());
        return nombre != null ? nombre : original.getNombre();
    }

    private static String limpiarNombre(String nombre) {
        return nombre == null || nombre.isBlank() ? null : nombre.trim();
    }

    private static String limpiarCodigo(String codigo) {
        String limpio = limpiarNombre(codigo);
        return limpio == null ? null : limpio.toUpperCase(Locale.ROOT);
    }

    private CategoriaEntity resolverCategoria(Long categoriaId, UserEntity user) {
        CategoriaEntity categoria = categoriaRepository.findById(categoriaId)
                .orElseThrow(() -> new EntityNotFoundException("Categoria no encontrada con id " + categoriaId));
        if (!categoria.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("La categoria no pertenece al usuario");
        }
        return categoria;
    }

    private void verificarPropiedad(InversionEntity inversion, UserEntity user) {
        if (!inversion.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a esta inversion");
        }
    }
}
