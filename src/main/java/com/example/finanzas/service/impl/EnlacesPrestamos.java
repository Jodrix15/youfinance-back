package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.PrestamoEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.PrestamoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Qué se puede cambiar en un movimiento que es un préstamo o su devolución. */
@Component
@RequiredArgsConstructor
class EnlacesPrestamos {

    private final PrestamoRepository prestamos;

    /** Lo que otros deben (o debían) de este gasto. */
    BigDecimal prestadoCon(Long transaccionId) {
        return suma(prestamos.findByTransaccionId(transaccionId));
    }

    void comprobarCambio(TransaccionEntity actual, TransaccionDTO nuevo, CuentaEntity cuentaNueva) {
        List<PrestamoEntity> suyos = prestamos.findByTransaccionId(actual.getId());
        if (!suyos.isEmpty()) {
            if (nuevo.tipoMovimiento() != TipoMovimientoEnum.GASTO) {
                throw new IllegalStateException("Te deben una parte de este gasto: quítalo antes en Me deben");
            }
            BigDecimal prestado = suma(suyos);
            if (nuevo.importe().abs().compareTo(prestado) < 0) {
                throw new IllegalArgumentException("De este gasto te deben " + FondosHuchas.euros(prestado)
                        + ": no puede ser de menos. Cámbialo antes en Me deben");
            }
        }
        prestamos.queDevuelve(actual.getId()).ifPresent(p -> {
            if (nuevo.tipoMovimiento() != TipoMovimientoEnum.INGRESO || cuentaNueva.esDeInversion()) {
                throw new IllegalStateException(
                        "Este ingreso es la devolución de " + p.getQuien() + ": quítala antes en Me deben");
            }
            BigDecimal maximo = p.getImporte().subtract(p.devuelto()).add(actual.getImporte());
            if (nuevo.importe().abs().compareTo(maximo) > 0) {
                throw new IllegalArgumentException(
                        p.getQuien() + " te debía " + FondosHuchas.euros(maximo) + ": no puede devolverte más");
            }
        });
    }

    void exigirSuelto(Long transaccionId) {
        if (!prestamos.findByTransaccionId(transaccionId).isEmpty() || prestamos.queDevuelve(transaccionId).isPresent()) {
            throw new IllegalStateException("Este movimiento está en Me deben: quítalo de allí antes de partirlo");
        }
    }

    private static BigDecimal suma(List<PrestamoEntity> prestamos) {
        return prestamos.stream().map(PrestamoEntity::getImporte).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
