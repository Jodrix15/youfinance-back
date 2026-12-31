package com.example.finanzas.service.impl;

import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.HuchaEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.HuchaMovimientoRepository;
import com.example.finanzas.repository.HuchaRepository;
import com.example.finanzas.repository.TransaccionRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Cuánto hay en cada hucha y qué se puede hacer con ella. Lo usan las huchas, las cuentas y la importación. */
@Component
@RequiredArgsConstructor
class FondosHuchas {

    private final HuchaRepository huchas;
    private final HuchaMovimientoRepository movimientos;
    private final TransaccionRepository transacciones;

    HuchaEntity cargar(Long id, UserEntity user) {
        HuchaEntity hucha = huchas.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Hucha no encontrada con id " + id));
        if (!hucha.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a esta hucha");
        }
        return hucha;
    }

    /** Una hucha en la que se puede meter y de la que se puede sacar dinero, en esa cuenta. */
    HuchaEntity cargarParaMover(Long id, Long cuentaId, UserEntity user) {
        HuchaEntity hucha = cargar(id, user);
        if (!hucha.getCuenta().getId().equals(cuentaId)) {
            throw new IllegalArgumentException("La hucha " + hucha.getNombre() + " no está en esa cuenta");
        }
        if (hucha.estaArchivada()) {
            throw new IllegalStateException("La hucha " + hucha.getNombre() + " está archivada");
        }
        if (hucha.isTodaLaCuenta()) {
            throw new IllegalStateException("La hucha " + hucha.getNombre()
                    + " usa todo el saldo de la cuenta: sube y baja con ella");
        }
        return hucha;
    }

    List<HuchaEntity> activas(Long cuentaId) {
        return huchas.findByCuentaId(cuentaId).stream().filter(h -> !h.estaArchivada()).toList();
    }

    void borrarDeCuenta(Long cuentaId) {
        huchas.deleteAll(huchas.findByCuentaId(cuentaId));
        huchas.flush();
    }

    BigDecimal saldo(CuentaEntity cuenta) {
        return cuenta.getSaldoInicial().add(transacciones.sumaDeCuenta(cuenta.getId()));
    }

    BigDecimal disponible(HuchaEntity hucha) {
        return hucha.isTodaLaCuenta()
                ? saldo(hucha.getCuenta())
                : movimientos.sumaDeHucha(hucha.getId()).add(transacciones.gastadoDeHucha(hucha.getId()));
    }

    /** Lo que queda en la cuenta sin repartir. Negativo si hay más en huchas que en la cuenta. */
    BigDecimal libre(CuentaEntity cuenta) {
        return activas(cuenta.getId()).stream()
                .map(this::disponible)
                .reduce(saldo(cuenta), BigDecimal::subtract);
    }

    void exigirQueHaya(HuchaEntity hucha, BigDecimal importe) {
        BigDecimal hay = disponible(hucha);
        if (hay.compareTo(importe) < 0) {
            throw new IllegalArgumentException("En " + hucha.getNombre() + " solo hay " + euros(hay));
        }
    }

    static String euros(BigDecimal importe) {
        return String.format(java.util.Locale.of("es", "ES"), "%,.2f", importe.max(BigDecimal.ZERO));
    }
}
