package com.example.finanzas.service.impl;
import com.example.finanzas.model.*;
import com.example.finanzas.model.Gastos.RecurrentePagoEntity;
import com.example.finanzas.model.enums.OrigenIngresoEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.service.CuentaService;

import com.example.finanzas.dto.cuenta.CuentaDTO;
import com.example.finanzas.dto.cuenta.ResumenCuentaResponse;
import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.movimiento.FiltroMovimientos;
import com.example.finanzas.dto.movimiento.EditarMovimientosDTO;
import com.example.finanzas.dto.movimiento.PartirMovimientoDTO;
import com.example.finanzas.repository.CategoriaRepository;
import com.example.finanzas.repository.CuentaRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.RecurrentePagoRepository;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.repository.TransaccionRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

@Service
@RequiredArgsConstructor
public class CuentaServiceImpl implements CuentaService {

    private final CuentaRepository repository;
    private final TransaccionRepository transaccionRepository;
    private final CategoriaRepository categoriaRepository;
    private final InversionRepository inversionRepository;
    private final HistorialInversiones historialInversiones;
    private final RecurrentePagoRepository recurrentePagoRepository;
    private final FondosHuchas fondosHuchas;
    private final EnlacesPrestamos enlacesPrestamos;

    // ── Lectura ──────────────────────────────────────────────────────────────

    public CuentaEntity getCuenta(Long id, UserEntity user) {
        CuentaEntity cuenta = cargarCuenta(id, user);
        cuenta.hidratarSaldo(transaccionRepository.sumaDeCuenta(id));
        return cuenta;
    }

    public List<CuentaEntity> getAllCuentas(UserEntity user) {
        List<CuentaEntity> cuentas = repository.findByUserId(user.getId());
        // Una sola consulta agregada para todas las cuentas (evita el N+1).
        Map<Long, BigDecimal> sumas = new HashMap<>();
        for (Object[] fila : transaccionRepository.sumaPorCuenta(user.getId())) {
            sumas.put(((Number) fila[0]).longValue(), new BigDecimal(fila[1].toString()));
        }
        cuentas.forEach(c -> c.hidratarSaldo(sumas.getOrDefault(c.getId(), BigDecimal.ZERO)));
        return cuentas;
    }

    public BigDecimal getImporteTotal(UserEntity user) {
        return getAllCuentas(user).stream()
                .filter(c -> !c.isExcluida())
                .map(CuentaEntity::getSaldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public ResumenCuentaResponse getResumen(UserEntity user, Integer anio, Integer mes) {
        // La página de Cuentas solo muestra las corrientes: el efectivo de las
        // cuentas de inversión se ve en Inversiones.
        List<CuentaEntity> cuentas = getAllCuentas(user).stream()
                .filter(c -> !c.esDeInversion())
                .toList();
        BigDecimal totalCuentas = cuentas.stream()
                .map(CuentaEntity::getSaldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        // Reutiliza el agregado por tipo del histórico (sin filtrar por cuenta ni texto).
        // Las transferencias vienen en el resultado pero se ignoran: un traspaso
        // entre cuentas propias no es ni ingreso ni gasto.
        for (Object[] fila : transaccionRepository.resumenPorTipo(user.getId(), FiltroMovimientos.delPeriodo(anio, mes))) {
            TipoMovimientoEnum tipo = (TipoMovimientoEnum) fila[0];
            BigDecimal suma = new BigDecimal(fila[1].toString());
            if (tipo == TipoMovimientoEnum.INGRESO) {
                ingresos = suma;
            } else if (tipo == TipoMovimientoEnum.GASTO) {
                gastos = suma.abs();
            }
        }
        BigDecimal diferencia = ingresos.subtract(gastos);

        return new ResumenCuentaResponse(totalCuentas, ingresos, gastos, diferencia, cuentas.size());
    }

    public List<TransaccionEntity> getAllTransacciones(Long cuentaId, UserEntity user) {
        return cargarCuenta(cuentaId, user).getTransacciones();
    }

    public TransaccionEntity getTransaccion(Long cuentaId, Long transaccionId, UserEntity user) {
        cargarCuenta(cuentaId, user);
        TransaccionEntity transaccion = transaccionRepository.findById(transaccionId)
                .orElseThrow(() -> new EntityNotFoundException("Transaccion no encontrada con id " + transaccionId));
        verificarTransaccionDeCuenta(transaccion, cuentaId);
        return transaccion;
    }

    // ── Cuentas ──────────────────────────────────────────────────────────────

    public CuentaEntity addCuenta(UserEntity user, CuentaDTO cuentaDTO) {
        CuentaEntity cuenta = new CuentaEntity();
        cuenta.setUser(user);
        cuenta.setNombreCuenta(cuentaDTO.nombreCuenta());
        cuenta.setSaldoInicial(cuentaDTO.saldoInicial());
        cuenta.setTipo(cuentaDTO.tipo() != null ? cuentaDTO.tipo() : TipoCuentaEnum.CORRIENTE);
        aplicarCamposInversion(cuenta, cuentaDTO, user);
        CuentaEntity guardada = repository.save(cuenta);
        guardada.hidratarSaldo(BigDecimal.ZERO);
        return guardada;
    }

    /**
     * Edita nombre y saldo inicial. Ojo: {@code saldoInicial} es el saldo de
     * partida, no el actual; el actual sale de sumarle los movimientos.
     */
    public CuentaEntity updateCuenta(Long id, CuentaDTO cuentaDTO, UserEntity user) {
        CuentaEntity cuenta = cargarCuenta(id, user);
        cuenta.setNombreCuenta(cuentaDTO.nombreCuenta());
        cuenta.setSaldoInicial(cuentaDTO.saldoInicial());
        // Sin tipo en el DTO (formulario de cuentas corrientes) no se tocan ni
        // el tipo ni los campos de inversión.
        if (cuentaDTO.tipo() != null) {
            if (cuentaDTO.tipo() != cuenta.getTipo() && inversionRepository.existsByCuentaId(id)) {
                throw new IllegalStateException(
                        "No se puede cambiar el tipo de una cuenta con inversiones asignadas.");
            }
            if (cuentaDTO.tipo() != cuenta.getTipo() && transaccionRepository.existsByCuentaId(id)) {
                throw new IllegalStateException(
                        "No se puede cambiar el tipo de una cuenta con movimientos.");
            }
            if (cuentaDTO.tipo() != cuenta.getTipo() && !fondosHuchas.activas(id).isEmpty()) {
                throw new IllegalStateException("No se puede cambiar el tipo de una cuenta con huchas.");
            }
            cuenta.setTipo(cuentaDTO.tipo());
            aplicarCamposInversion(cuenta, cuentaDTO, user);
        }
        CuentaEntity guardada = repository.save(cuenta);
        guardada.hidratarSaldo(transaccionRepository.sumaDeCuenta(id));
        return guardada;
    }

    @Transactional
    public void deleteCuenta(Long id, UserEntity user) {
        CuentaEntity cuenta = cargarCuenta(id, user);
        if (transaccionRepository.existsByCuentaId(id)) {
            throw new IllegalStateException(
                    "No se puede eliminar una cuenta con transacciones asociadas. Elimina primero sus movimientos.");
        }
        if (transaccionRepository.existsByCuentaContrapartidaId(id)) {
            throw new IllegalStateException(
                    "No se puede eliminar una cuenta que interviene en transferencias. Elimina primero esos traspasos.");
        }
        if (inversionRepository.existsByCuentaId(id)) {
            throw new IllegalStateException(
                    "No se puede eliminar una cuenta de inversión con posiciones. Elimínalas o muévelas a otra cuenta.");
        }
        exigirSinHuchas(id, "eliminarla");
        fondosHuchas.borrarDeCuenta(id);
        repository.delete(cuenta);
    }

    @Override
    @Transactional
    public CuentaEntity cerrar(Long id, Long destinoId, UserEntity user) {
        CuentaEntity cuenta = getCuenta(id, user);
        if (cuenta.getCerradaEl() != null) {
            throw new IllegalStateException("La cuenta ya está cerrada");
        }
        if (inversionRepository.existsByCuentaId(id)) {
            throw new IllegalStateException("Esta cuenta tiene posiciones: véndelas o muévelas a otra cuenta antes de cerrarla.");
        }
        exigirSinHuchas(id, "cerrarla");
        BigDecimal saldo = cuenta.getSaldo();
        if (saldo.signum() != 0) {
            if (destinoId == null) {
                throw new IllegalArgumentException("Elige a qué cuenta pasa el saldo antes de cerrarla");
            }
            // Con saldo negativo, el dinero va al revés: la otra cuenta lo cubre.
            boolean sobra = saldo.signum() > 0;
            addTransaccionToCuenta(sobra ? id : destinoId, new TransaccionDTO(TipoMovimientoEnum.TRANSFERENCIA,
                    null, sobra ? destinoId : id, saldo.abs(), "Cierre de " + cuenta.getNombreCuenta(),
                    LocalDate.now()), user);
        }
        cuenta.setCerradaEl(LocalDate.now());
        CuentaEntity guardada = repository.save(cuenta);
        guardada.hidratarSaldo(transaccionRepository.sumaDeCuenta(id));
        return guardada;
    }

    @Override
    public CuentaEntity reabrir(Long id, UserEntity user) {
        CuentaEntity cuenta = getCuenta(id, user);
        cuenta.setCerradaEl(null);
        BigDecimal saldo = cuenta.getSaldo();
        CuentaEntity guardada = repository.save(cuenta);
        guardada.hidratarSaldo(saldo.subtract(guardada.getSaldoInicial()));
        return guardada;
    }

    private void exigirSinHuchas(Long cuentaId, String que) {
        if (!fondosHuchas.activas(cuentaId).isEmpty()) {
            throw new IllegalStateException("Esta cuenta tiene huchas: archívalas o elimínalas antes de " + que + ".");
        }
    }

    /** Una cuenta cerrada se queda a 0: tocar sus movimientos la descuadraría. */
    private static void exigirAbierta(CuentaEntity cuenta) {
        if (cuenta != null && cuenta.getCerradaEl() != null) {
            throw new IllegalStateException("La cuenta " + cuenta.getNombreCuenta()
                    + " está cerrada. Reábrela para cambiar sus movimientos.");
        }
    }

    // ── Transacciones ────────────────────────────────────────────────────────

    /** En una cuenta de inversión el dinero sale con aportaciones a posiciones o transferencias. */
    private static final String SIN_GASTOS_EN_INVERSION =
            "En una cuenta de inversión solo se registran ingresos y transferencias: "
                    + "las aportaciones se hacen desde las posiciones.";

    private static final String INVERSION_SOLO_DESDE_POSICIONES =
            "Las aportaciones y ventas se registran desde las posiciones, no a mano.";

    private static final String INVERSION_NO_CAMBIA_DE_CUENTA =
            "Una aportación o venta no se puede cambiar de cuenta: pertenece a su posición.";

    @Transactional
    public TransaccionEntity addTransaccionToCuenta(Long cuentaId, TransaccionDTO transaccionDTO, UserEntity user) {
        return addTransaccion(cuentaId, transaccionDTO, user, transaccionRepository::save);
    }

    @Transactional
    public void addTransacciones(List<NuevaTransaccion> nuevas, UserEntity user) {
        List<TransaccionEntity> apuntes = new ArrayList<>();
        for (NuevaTransaccion nueva : nuevas) {
            addTransaccion(nueva.cuentaId(), nueva.datos(), user, apunte -> {
                apuntes.add(apunte);
                return apunte;
            });
        }
        transaccionRepository.insertarEnLote(apuntes);
    }

    @Transactional
    public TransaccionEntity apuntarSinCategoria(Long cuentaId, TipoMovimientoEnum tipo, BigDecimal importe,
                                                 String descripcion, LocalDate fecha, UserEntity user) {
        CuentaEntity cuenta = cargarCuenta(cuentaId, user);
        exigirAbierta(cuenta);
        if (cuenta.esDeInversion()) {
            throw new IllegalArgumentException("El dinero prestado sale de una cuenta corriente y vuelve a una");
        }
        TransaccionEntity transaccion = new TransaccionEntity();
        transaccion.setUser(user);
        transaccion.setCuenta(cuenta);
        aplicarDTO(transaccion, new TransaccionDTO(tipo, null, null, importe, descripcion, fecha), user);
        return transaccionRepository.save(transaccion);
    }

    /** Aplica las reglas y entrega cada apunte a {@code guardar}: al momento o todos juntos al final. */
    private TransaccionEntity addTransaccion(Long cuentaId, TransaccionDTO transaccionDTO, UserEntity user,
                                             UnaryOperator<TransaccionEntity> guardar) {
        CuentaEntity cuenta = cargarCuenta(cuentaId, user);
        exigirAbierta(cuenta);
        validarDTO(transaccionDTO, cuentaId);
        exigirCategoria(transaccionDTO);
        if (cuenta.esDeInversion() && transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.GASTO) {
            throw new IllegalArgumentException(SIN_GASTOS_EN_INVERSION);
        }

        if (transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.TRANSFERENCIA) {
            return crearTransferencia(cuenta, transaccionDTO, user, guardar);
        }
        if (transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.INVERSION) {
            throw new IllegalArgumentException(INVERSION_SOLO_DESDE_POSICIONES);
        }

        TransaccionEntity transaccion = new TransaccionEntity();
        transaccion.setUser(user);
        transaccion.setCuenta(cuenta);
        aplicarDTO(transaccion, transaccionDTO, user);
        return guardar.apply(transaccion);
    }

    @Transactional
    public TransaccionEntity updateTransaccion(Long cuentaId, Long transaccionId, TransaccionDTO transaccionDTO, UserEntity user) {
        TransaccionEntity transaccion = getTransaccion(cuentaId, transaccionId, user);
        boolean cambiaDeCuenta = transaccionDTO.cuentaId() != null && !transaccionDTO.cuentaId().equals(cuentaId);
        // Las reglas que siguen son las de la cuenta en la que va a quedar.
        CuentaEntity cuenta = cambiaDeCuenta
                ? cargarCuenta(transaccionDTO.cuentaId(), user)
                : transaccion.getCuenta();
        exigirAbierta(cuenta);
        exigirAbierta(transaccion.getCuenta());
        exigirAbierta(transaccion.getCuentaContrapartida());
        validarDTO(transaccionDTO, cuenta.getId());
        // Un préstamo o su devolución no llevan categoría y se pueden seguir editando sin ella.
        if (transaccion.getCategoria() != null || transaccion.getTipoMovimiento() != transaccionDTO.tipoMovimiento()) {
            exigirCategoria(transaccionDTO);
        }
        enlacesPrestamos.comprobarCambio(transaccion, transaccionDTO, cuenta);
        if (cambiaDeCuenta && transaccion.getTipoMovimiento() == TipoMovimientoEnum.INVERSION) {
            throw new IllegalArgumentException(INVERSION_NO_CAMBIA_DE_CUENTA);
        }
        // Los gastos que ya existían en cuentas de inversión se pueden seguir editando;
        // lo que no se permite es convertir otro movimiento en gasto.
        if (cuenta.esDeInversion()
                && transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.GASTO
                && (cambiaDeCuenta || transaccion.getTipoMovimiento() != TipoMovimientoEnum.GASTO)) {
            throw new IllegalArgumentException(SIN_GASTOS_EN_INVERSION);
        }

        if (transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.INVERSION
                && transaccion.getTipoMovimiento() != TipoMovimientoEnum.INVERSION) {
            throw new IllegalArgumentException(INVERSION_SOLO_DESDE_POSICIONES);
        }

        boolean era = transaccion.esTransferencia();
        boolean sera = transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.TRANSFERENCIA;

        // Pasar de transferencia a movimiento normal (o al revés) cambia el
        // número de apuntes, así que se rehace en vez de parchearse.
        if (era != sera) {
            borrarApuntes(transaccion);
            return addTransaccionToCuenta(cuenta.getId(), transaccionDTO, user);
        }

        if (sera) {
            return actualizarTransferencia(transaccion, cuenta, transaccionDTO, user);
        }

        // La categoría se comprueba con la cuenta nueva antes de tocar nada.
        validarCategoria(cuenta, transaccionDTO.tipoMovimiento(), resolverCategoria(transaccionDTO.categoriaId(), user));
        boolean cambiaFechaOTipo = transaccion.getTipoMovimiento() != transaccionDTO.tipoMovimiento()
                || !Objects.equals(transaccion.getFechaTransaccion(), transaccionDTO.fecha());
        if (cambiaDeCuenta) {
            transaccion.setInversionId(null);
        }
        transaccion.setCuenta(cuenta);
        LocalDate fechaAnterior = transaccion.getFechaTransaccion();
        aplicarDTO(transaccion, transaccionDTO, user);
        if (transaccion.getTipoMovimiento() == TipoMovimientoEnum.INVERSION
                && !Objects.equals(fechaAnterior, transaccion.getFechaTransaccion())) {
            // El dinero pasó del efectivo a la posición (o al revés) otro día: el valor
            // de las posiciones se mueve con él para no contarlo dos veces.
            BigDecimal enPosiciones = historialInversiones
                    .cambiarFechaOperacion(transaccion.getId(), transaccion.getFechaTransaccion())
                    .orElse(transaccion.getImporte().negate());
            historialInversiones.desplazar(user, cuenta, transaccion.getFechaTransaccion(), enPosiciones);
            historialInversiones.desplazar(user, cuenta, fechaAnterior, enPosiciones.negate());
        }
        if (cambiaFechaOTipo) {
            soltarPagoSiYaNoVale(transaccion);
        }
        return transaccionRepository.save(transaccion);
    }

    /**
     * Si era el pago de un recurrente y ha dejado de ser un gasto o se ha ido a
     * otra época, ese mes deja de constar como pagado. Al borrar el movimiento
     * no hace falta: el enlace se borra con él.
     */
    private void soltarPagoSiYaNoVale(TransaccionEntity transaccion) {
        recurrentePagoRepository.findByTransaccionId(transaccion.getId())
                .filter(p -> !RecurrentePagoEntity.puedePagar(transaccion, YearMonth.from(p.getMes())))
                .ifPresent(recurrentePagoRepository::delete);
    }

    @Transactional
    public void deleteTransaccion(Long cuentaId, Long transaccionId, UserEntity user) {
        borrarApuntes(getTransaccion(cuentaId, transaccionId, user));
    }

    // ── Varios movimientos a la vez ──────────────────────────────────────────

    /**
     * Completa cada movimiento con sus datos actuales y lo pasa por
     * {@link #updateTransaccion}, así valen las mismas reglas que al editarlo de
     * uno en uno.
     */
    @Transactional
    public void editarMovimientos(EditarMovimientosDTO cambios, UserEntity user) {
        for (TransaccionEntity t : cargarMovimientos(cambios.ids(), user)) {
            if (t.esTransferencia() && cambios.categoriaId() != null) {
                throw new IllegalArgumentException("Una transferencia no lleva categoría");
            }
            if (!t.esTransferencia() && cambios.otraCuentaId() != null) {
                throw new IllegalArgumentException("Solo una transferencia tiene otra cuenta");
            }
            Long categoriaActual = t.getCategoria() != null ? t.getCategoria().getId() : null;
            Long otraActual = t.getCuentaContrapartida() != null ? t.getCuentaContrapartida().getId() : null;
            String descripcion = cambios.descripcion() == null ? t.getDescripcion() : cambios.descripcion().strip();
            updateTransaccion(t.getCuenta().getId(), t.getId(), new TransaccionDTO(
                    t.getTipoMovimiento(),
                    cambios.categoriaId() != null ? cambios.categoriaId() : categoriaActual,
                    cambios.otraCuentaId() != null ? cambios.otraCuentaId() : otraActual,
                    cambios.importe() != null ? cambios.importe() : t.getImporte().abs(),
                    descripcion == null || descripcion.isEmpty() ? null : descripcion,
                    cambios.fecha() != null ? cambios.fecha() : t.getFechaTransaccion(),
                    cambios.cuentaId()), user);
        }
    }

    @Transactional
    public void borrarMovimientos(List<Long> ids, UserEntity user) {
        Set<String> transferenciasBorradas = new HashSet<>();
        for (TransaccionEntity t : cargarMovimientos(ids, user)) {
            // Si vienen los dos apuntes de una transferencia, el primero ya se lleva al otro.
            if (t.getTransferenciaId() == null || transferenciasBorradas.add(t.getTransferenciaId())) {
                borrarApuntes(t);
            }
        }
    }

    /**
     * El movimiento se queda con la primera parte y el resto se crean a su lado,
     * en la misma cuenta y con la misma fecha: el saldo no cambia. No quedan
     * enlazados; cada parte es desde entonces un movimiento más. Si pagaba un mes
     * de un recurrente, lo siguen pagando todas: lo pagado no cambia por partirlo.
     */
    @Transactional
    public void partirMovimiento(Long id, List<PartirMovimientoDTO.Parte> partes, UserEntity user) {
        TransaccionEntity original = cargarMovimientos(List.of(id), user).get(0);
        TipoMovimientoEnum tipo = original.getTipoMovimiento();
        if (tipo != TipoMovimientoEnum.GASTO && tipo != TipoMovimientoEnum.INGRESO) {
            throw new IllegalArgumentException("Solo se parten los gastos y los ingresos");
        }
        enlacesPrestamos.exigirSuelto(id);
        BigDecimal suma = partes.stream()
                .map(PartirMovimientoDTO.Parte::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (suma.compareTo(original.getImporte().abs()) != 0) {
            throw new IllegalArgumentException("Las partes tienen que sumar el importe del movimiento");
        }
        Long cuentaId = original.getCuenta().getId();
        List<TransaccionDTO> nuevos = partes.stream()
                .map(p -> new TransaccionDTO(tipo, p.categoriaId(), null, p.importe(),
                        p.descripcion() == null || p.descripcion().isBlank() ? null : p.descripcion().strip(),
                        original.getFechaTransaccion(), null))
                .toList();
        updateTransaccion(cuentaId, id, nuevos.get(0), user);
        List<TransaccionEntity> resto = nuevos.stream().skip(1)
                .map(dto -> addTransaccionToCuenta(cuentaId, dto, user))
                .toList();
        // Un dividendo partido sigue siendo de su posición, exista o no todavía.
        // Y lo pagado con una hucha lo sigue pagando ella: partirlo no la cambia.
        resto.forEach(t -> {
            t.setInversionId(original.getInversionId());
            t.setHucha(original.getHucha());
        });
        recurrentePagoRepository.findByTransaccionId(id).ifPresent(pago -> repartirPago(pago, resto));
    }

    private void repartirPago(RecurrentePagoEntity pago, List<TransaccionEntity> resto) {
        // El pago puede estar ya partido de antes.
        int parte = recurrentePagoRepository
                .findByGastoRecurrenteIdAndMes(pago.getGastoRecurrente().getId(), pago.getMes()).stream()
                .mapToInt(RecurrentePagoEntity::getParte)
                .max().orElse(pago.getParte());
        for (TransaccionEntity movimiento : resto) {
            RecurrentePagoEntity otra = new RecurrentePagoEntity();
            otra.setGastoRecurrente(pago.getGastoRecurrente());
            otra.setMes(pago.getMes());
            otra.setTransaccion(movimiento);
            otra.setParte(++parte);
            recurrentePagoRepository.save(otra);
        }
    }

    private List<TransaccionEntity> cargarMovimientos(List<Long> ids, UserEntity user) {
        List<Long> distintos = ids.stream().distinct().toList();
        List<TransaccionEntity> movimientos = transaccionRepository.findAllById(distintos);
        if (movimientos.size() != distintos.size()) {
            throw new EntityNotFoundException("Alguno de los movimientos ya no existe");
        }
        movimientos.forEach(t -> verificarPropiedad(t.getCuenta(), user));
        return movimientos;
    }

    // ── Transferencias ───────────────────────────────────────────────────────

    /**
     * Doble apunte: salida negativa en la cuenta origen y entrada positiva en la
     * de destino, ligados por el mismo {@code transferenciaId}. Así el saldo de
     * cada cuenta sigue siendo la simple suma de sus movimientos y el traspaso
     * no altera el patrimonio total.
     */
    private TransaccionEntity crearTransferencia(CuentaEntity origen, TransaccionDTO dto, UserEntity user,
                                                 UnaryOperator<TransaccionEntity> guardar) {
        CuentaEntity destino = cargarCuenta(dto.cuentaDestinoId(), user);
        exigirAbierta(destino);
        String grupo = UUID.randomUUID().toString();
        BigDecimal magnitud = dto.importe().abs();

        TransaccionEntity salida = nuevoApunte(user, origen, destino, magnitud.negate(), grupo, dto);
        TransaccionEntity entrada = nuevoApunte(user, destino, origen, magnitud, grupo, dto);

        guardar.apply(entrada);
        // Se devuelve el apunte de la cuenta desde la que se ha creado.
        return guardar.apply(salida);
    }

    private TransaccionEntity nuevoApunte(UserEntity user, CuentaEntity cuenta, CuentaEntity contrapartida,
                                          BigDecimal importeConSigno, String grupo, TransaccionDTO dto) {
        TransaccionEntity apunte = new TransaccionEntity();
        apunte.setUser(user);
        apunte.setCuenta(cuenta);
        apunte.setCuentaContrapartida(contrapartida);
        apunte.setTransferenciaId(grupo);
        apunte.setCategoria(null);
        apunte.setImporte(importeConSigno);
        aplicarComunes(apunte, dto);
        return apunte;
    }

    /**
     * Edita los dos apuntes a la vez. El apunte sobre el que se edita conserva
     * su papel (si era la salida sigue siéndolo), y {@code cuentaDestinoId} se
     * interpreta siempre como "la otra cuenta"; así editar desde el lado
     * receptor nunca invierte el sentido del traspaso sin avisar.
     */
    private TransaccionEntity actualizarTransferencia(TransaccionEntity apunte, CuentaEntity cuenta,
                                                      TransaccionDTO dto, UserEntity user) {
        TransaccionEntity contrario = transaccionRepository.findByTransferenciaId(apunte.getTransferenciaId()).stream()
                .filter(a -> !a.getId().equals(apunte.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "La transferencia no tiene apunte de contrapartida; elimínala y vuelve a crearla."));

        CuentaEntity otraCuenta = cargarCuenta(dto.cuentaDestinoId(), user);
        exigirAbierta(otraCuenta);
        BigDecimal magnitud = dto.importe().abs();
        boolean apunteEsSalida = apunte.getImporte().signum() < 0;

        aplicarComunes(apunte, dto);
        apunte.setImporte(apunteEsSalida ? magnitud.negate() : magnitud);
        apunte.setCuenta(cuenta);
        apunte.setCuentaContrapartida(otraCuenta);

        aplicarComunes(contrario, dto);
        contrario.setImporte(apunteEsSalida ? magnitud : magnitud.negate());
        contrario.setCuenta(otraCuenta);
        contrario.setCuentaContrapartida(cuenta);

        transaccionRepository.save(contrario);
        return transaccionRepository.save(apunte);
    }

    /** Borra la transacción y, si es una transferencia, también su contrapartida. */
    private void borrarApuntes(TransaccionEntity transaccion) {
        exigirAbierta(transaccion.getCuenta());
        exigirAbierta(transaccion.getCuentaContrapartida());
        if (transaccion.esTransferencia() && transaccion.getTransferenciaId() != null) {
            transaccionRepository.deleteAll(
                    transaccionRepository.findByTransferenciaId(transaccion.getTransferenciaId()));
            return;
        }
        transaccionRepository.delete(transaccion);
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    /** Carga y comprueba propiedad, sin calcular el saldo (rutas de escritura). */
    private CuentaEntity cargarCuenta(Long id, UserEntity user) {
        CuentaEntity cuenta = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Cuenta no encontrada con id " + id));
        verificarPropiedad(cuenta, user);
        return cuenta;
    }

    /**
     * Plataforma, color y cuenta vinculada. En una cuenta corriente la
     * plataforma y la vinculada no tienen sentido y se limpian.
     */
    private void aplicarCamposInversion(CuentaEntity cuenta, CuentaDTO dto, UserEntity user) {
        cuenta.setColor(dto.color());
        if (!cuenta.esDeInversion()) {
            cuenta.setPlataforma(null);
            cuenta.setCuentaVinculada(null);
            return;
        }
        cuenta.setPlataforma(dto.plataforma());
        if (dto.cuentaVinculadaId() == null) {
            cuenta.setCuentaVinculada(null);
            return;
        }
        CuentaEntity vinculada = cargarCuenta(dto.cuentaVinculadaId(), user);
        if (vinculada.esDeInversion()) {
            throw new IllegalArgumentException("La cuenta vinculada debe ser una cuenta corriente");
        }
        cuenta.setCuentaVinculada(vinculada);
    }

    private void validarDTO(TransaccionDTO dto, Long cuentaOrigenId) {
        if (dto.huchaId() != null && dto.huchaId() != 0 && dto.tipoMovimiento() != TipoMovimientoEnum.GASTO) {
            throw new IllegalArgumentException("Solo un gasto se puede pagar con una hucha");
        }
        if (dto.tipoMovimiento() == TipoMovimientoEnum.TRANSFERENCIA) {
            if (dto.cuentaDestinoId() == null) {
                throw new IllegalArgumentException("Una transferencia necesita una cuenta de destino");
            }
            if (dto.cuentaDestinoId().equals(cuentaOrigenId)) {
                throw new IllegalArgumentException("La cuenta de origen y la de destino no pueden ser la misma");
            }
        }
    }

    private static void exigirCategoria(TransaccionDTO dto) {
        if (dto.tipoMovimiento() != TipoMovimientoEnum.TRANSFERENCIA && dto.categoriaId() == null) {
            throw new IllegalArgumentException("La categoría es obligatoria");
        }
    }

    private void aplicarComunes(TransaccionEntity transaccion, TransaccionDTO dto) {
        transaccion.setTipoMovimiento(dto.tipoMovimiento());
        transaccion.setDescripcion(dto.descripcion());
        transaccion.setFechaTransaccion(dto.fecha());
    }

    private void aplicarDTO(TransaccionEntity transaccion, TransaccionDTO transaccionDTO, UserEntity user) {
        CategoriaEntity categoria = resolverCategoria(transaccionDTO.categoriaId(), user);
        validarCategoria(transaccion.getCuenta(), transaccionDTO.tipoMovimiento(), categoria);
        // Antes de tocar el importe: se compara con lo que ya había salido de la hucha.
        transaccion.setHucha(resolverHucha(transaccion, transaccionDTO, user));
        // Una venta es un apunte INVERSION positivo: editarla no puede darle la vuelta.
        boolean eraVenta = transaccion.getTipoMovimiento() == TipoMovimientoEnum.INVERSION
                && transaccion.getImporte().signum() > 0;
        boolean sigueSiendoVenta = eraVenta && transaccionDTO.tipoMovimiento() == TipoMovimientoEnum.INVERSION;
        aplicarComunes(transaccion, transaccionDTO);
        transaccion.setCategoria(categoria);
        transaccion.setImporte(sigueSiendoVenta
                ? transaccionDTO.importe().abs()
                : conSigno(transaccionDTO.importe(), transaccionDTO.tipoMovimiento()));
        transaccion.setTransferenciaId(null);
        transaccion.setCuentaContrapartida(null);
        aplicarPosicion(transaccion, transaccionDTO.inversionId(), user);
    }

    /** Con qué hucha se paga el gasto, después de comprobar que le llega. */
    private HuchaEntity resolverHucha(TransaccionEntity transaccion, TransaccionDTO dto, UserEntity user) {
        Long pedida = dto.huchaId();
        CuentaEntity cuenta = transaccion.getCuenta();
        if (dto.tipoMovimiento() != TipoMovimientoEnum.GASTO || cuenta.esDeInversion()) {
            return null;
        }
        HuchaEntity anterior = transaccion.getHucha();
        boolean sigue = anterior != null && (pedida == null || pedida.equals(anterior.getId()));
        if (sigue && !anterior.getCuenta().getId().equals(cuenta.getId())
                || !sigue && (pedida == null || pedida == 0)) {
            return null;
        }
        HuchaEntity hucha = sigue ? anterior : fondosHuchas.cargarParaMover(pedida, cuenta.getId(), user);
        BigDecimal demas = sigue ? dto.importe().abs().subtract(transaccion.getImporte().abs()) : dto.importe().abs();
        if (demas.signum() > 0 && !hucha.estaArchivada()) {
            fondosHuchas.exigirQueHaya(hucha, demas);
        }
        return hucha;
    }

    /** De qué posición es un dividendo o un interés. */
    private void aplicarPosicion(TransaccionEntity transaccion, Long pedida, UserEntity user) {
        boolean puede = transaccion.getTipoMovimiento() == TipoMovimientoEnum.INGRESO
                && transaccion.getCuenta().esDeInversion();
        if (pedida != null && pedida != 0 && !pedida.equals(transaccion.getInversionId())) {
            InversionEntity posicion = inversionRepository.findById(pedida)
                    .orElseThrow(() -> new EntityNotFoundException("Inversion no encontrada con id " + pedida));
            if (!posicion.getUser().getId().equals(user.getId())) {
                throw new AccessDeniedException("No tienes acceso a esta inversion");
            }
            if (!puede || posicion.getCuenta() == null
                    || !posicion.getCuenta().getId().equals(transaccion.getCuenta().getId())) {
                throw new IllegalArgumentException("Solo un ingreso de la misma cuenta puede ser de esa posición");
            }
            transaccion.setInversionId(pedida);
        } else if (!puede || pedida != null && pedida == 0) {
            transaccion.setInversionId(null);
        }
    }

    private static void validarCategoria(CuentaEntity cuenta, TipoMovimientoEnum tipo, CategoriaEntity categoria) {
        if (categoria == null) {
            return;
        }
        if (categoria.getTipo() != tipo) {
            throw new IllegalArgumentException("La categoría no corresponde al tipo de movimiento");
        }
        if (cuenta.esDeInversion() && tipo == TipoMovimientoEnum.INGRESO
                && categoria.getOrigenIngreso() != OrigenIngresoEnum.INVERSION) {
            throw new IllegalArgumentException(
                    "En una cuenta de inversión los ingresos deben usar una categoría de la familia Inversión");
        }
    }

    /** Importe con signo: negativo para gasto/inversión, positivo para ingreso. */
    private static BigDecimal conSigno(BigDecimal importe, TipoMovimientoEnum tipo) {
        if (importe == null) return BigDecimal.ZERO;
        BigDecimal magnitud = importe.abs();
        return tipo.restaDelSaldo() ? magnitud.negate() : magnitud;
    }

    private CategoriaEntity resolverCategoria(Long categoriaId, UserEntity user) {
        if (categoriaId == null) {
            return null;
        }
        CategoriaEntity categoria = categoriaRepository.findById(categoriaId)
                .orElseThrow(() -> new EntityNotFoundException("Categoria no encontrada con id " + categoriaId));
        if (!categoria.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("La categoria no pertenece al usuario");
        }
        return categoria;
    }

    private void verificarPropiedad(CuentaEntity cuenta, UserEntity user) {
        if (!cuenta.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a esta cuenta");
        }
    }

    private void verificarTransaccionDeCuenta(TransaccionEntity transaccion, Long cuentaId) {
        if (!transaccion.getCuenta().getId().equals(cuentaId)) {
            throw new EntityNotFoundException("Transaccion no encontrada en esta cuenta");
        }
    }
}
