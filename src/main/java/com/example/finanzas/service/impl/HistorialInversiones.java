package com.example.finanzas.service.impl;

import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.InversionOperacionEntity;
import com.example.finanzas.model.InversionValorEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.InversionOperacionRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.InversionValorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Guarda cuánto valían las posiciones de cada cuenta de inversión. El valor de
 * una posición se sobrescribe al actualizarla; aquí queda el rastro. También guarda
 * cada operación.
 */
@Component
@RequiredArgsConstructor
public class HistorialInversiones {

    /** Clave de las posiciones sin cuenta. */
    static final Long SIN_CUENTA = 0L;

    private final InversionValorRepository repository;
    private final InversionRepository inversionRepository;
    private final InversionOperacionRepository operacionRepository;

    /** Guarda la operación con los datos que tiene ahora la posición: mañana puede no existir. */
    void registrarOperacion(InversionOperacionEntity operacion, InversionEntity inversion) {
        operacion.setUser(inversion.getUser());
        operacion.setInversionId(inversion.getId());
        operacion.setNombre(inversion.getNombreVisible());
        operacion.setCodigo(inversion.getCodigo());
        operacion.setCuenta(inversion.getCuenta());
        operacionRepository.save(operacion);
    }

    /**
     * Si se cambia la fecha del movimiento de una operación, la operación va con él.
     * Devuelve lo que entró en la posición (negativo si salió): la comisión del
     * movimiento no cuenta. Vacío si el movimiento no tiene operación guardada.
     */
    Optional<BigDecimal> cambiarFechaOperacion(Long transaccionId, LocalDate fecha) {
        return operacionRepository.findByTransaccionId(transaccionId).map(o -> {
            o.setFecha(fecha);
            return o.getAportadoBaja() == null ? o.getImporte() : o.getImporte().negate();
        });
    }

    /** Apunta el valor de hoy de cada cuenta que haya cambiado. Se llama tras tocar cualquier posición. */
    @Transactional
    public void registrarHoy(UserEntity user) {
        LocalDate hoy = LocalDate.now();
        Map<Long, BigDecimal> actual = new HashMap<>();
        Map<Long, CuentaEntity> cuentas = new HashMap<>();
        for (InversionEntity i : inversionRepository.findByUserId(user.getId())) {
            actual.merge(clave(i.getCuenta()), i.getCapitalTotal(), BigDecimal::add);
            cuentas.put(clave(i.getCuenta()), i.getCuenta());
        }
        Map<Long, List<InversionValorEntity>> guardado = porCuenta(user);
        guardado.forEach((clave, filas) -> {
            // Una cuenta que se ha quedado sin posiciones pasa a valer 0 desde hoy.
            actual.putIfAbsent(clave, BigDecimal.ZERO);
            cuentas.putIfAbsent(clave, filas.get(0).getCuenta());
        });
        actual.forEach((clave, valor) -> {
            List<InversionValorEntity> filas = guardado.getOrDefault(clave, List.of());
            InversionValorEntity ultima = vigente(filas, hoy);
            if (ultima == null || ultima.getValor().compareTo(valor) != 0) {
                fijar(user, cuentas.get(clave), filas, hoy, valor);
            }
        });
    }

    /**
     * Pasa un importe a la fecha en que ocurrió: suma {@code importe} al valor de
     * la cuenta desde {@code fecha} hasta ayer (hoy lo pone {@link #registrarHoy}).
     * Así una venta con fecha de la semana pasada no cuenta el dinero dos veces.
     */
    @Transactional
    public void desplazar(UserEntity user, CuentaEntity cuenta, LocalDate fecha, BigDecimal importe) {
        LocalDate hoy = LocalDate.now();
        if (fecha == null || !fecha.isBefore(hoy) || importe.signum() == 0) {
            return;
        }
        List<InversionValorEntity> filas = porCuenta(user).getOrDefault(clave(cuenta), List.of());
        InversionValorEntity base = vigente(filas, fecha);
        if (base != null && base.getFecha().isBefore(fecha)) {
            fijar(user, cuenta, filas, fecha, base.getValor().add(importe));
        } else if (base == null && importe.signum() > 0 && filas.stream().noneMatch(InversionValorEntity::isPrimera)) {
            // Entonces no había nada en la cuenta: su valor empieza con esta aportación.
            fijar(user, cuenta, filas, fecha, importe);
        }
        for (InversionValorEntity f : filas) {
            if (f.getFecha().isBefore(hoy) && (f.getFecha().isAfter(fecha) || f.getFecha().isEqual(fecha))) {
                f.setValor(f.getValor().add(importe));
                repository.save(f);
            }
        }
    }

    /** Corrige el valor de un día pasado; null quita la corrección (nunca el primer valor). */
    @Transactional
    public void corregir(UserEntity user, CuentaEntity cuenta, LocalDate fecha, BigDecimal valor) {
        List<InversionValorEntity> filas = porCuenta(user).getOrDefault(clave(cuenta), List.of());
        if (valor != null) {
            fijar(user, cuenta, filas, fecha, valor);
            return;
        }
        filas.stream().filter(f -> f.getFecha().isEqual(fecha) && !f.isPrimera()).forEach(repository::delete);
    }

    Map<Long, List<InversionValorEntity>> porCuenta(UserEntity user) {
        Map<Long, List<InversionValorEntity>> mapa = new HashMap<>();
        for (InversionValorEntity f : repository.findByUserIdOrderByFecha(user.getId())) {
            mapa.computeIfAbsent(clave(f.getCuenta()), k -> new ArrayList<>()).add(f);
        }
        return mapa;
    }

    static Long clave(CuentaEntity cuenta) {
        return cuenta == null ? SIN_CUENTA : cuenta.getId();
    }

    /** La fila que vale en una fecha, o null si aún no había ninguna. Las filas llegan por fecha. */
    static InversionValorEntity vigente(List<InversionValorEntity> filas, LocalDate fecha) {
        InversionValorEntity ultima = null;
        for (InversionValorEntity f : filas) {
            if (f.getFecha().isAfter(fecha)) {
                break;
            }
            ultima = f;
        }
        return ultima;
    }

    private void fijar(UserEntity user, CuentaEntity cuenta, List<InversionValorEntity> filas,
                       LocalDate fecha, BigDecimal valor) {
        InversionValorEntity fila = filas.stream().filter(f -> f.getFecha().isEqual(fecha)).findFirst()
                .orElseGet(() -> {
                    InversionValorEntity nueva = new InversionValorEntity();
                    nueva.setUser(user);
                    nueva.setCuenta(cuenta);
                    nueva.setFecha(fecha);
                    return nueva;
                });
        fila.setValor(valor);
        repository.save(fila);
    }
}
