package com.example.finanzas.dto.inversion;

import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.enums.DivisaEnum;
import com.example.finanzas.model.enums.SectorEnum;
import com.example.finanzas.model.enums.ZonaEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record InversionResponse(
        Long id,
        // Activo concreto; null en posiciones sin nombre (usar categoriaNombre).
        String nombre,
        Long categoriaId,
        String categoriaNombre,
        // Color de la categoría; null en categorías antiguas sin color asignado.
        String categoriaColor,
        // Cuenta de inversión; null en posiciones "sin cuenta".
        Long cuentaId,
        String cuentaNombre,
        BigDecimal capitalAportado,
        BigDecimal capitalTotal,
        BigDecimal plusvalia,
        BigDecimal porcentajePlusvalia,
        String codigo,
        // Con cantidad, capitalTotal = cantidad × precio. Null = el valor va a mano.
        BigDecimal cantidad,
        BigDecimal precio,
        LocalDate precioFecha,
        BigDecimal precioMedio,
        boolean noCotiza,
        // True = el precio llega solo; false = a mano.
        boolean precioAutomatico,
        // Null = sin indicar.
        DivisaEnum divisa,
        // Porcentaje de cada una; lo que falta hasta 100 está sin indicar.
        Map<ZonaEnum, BigDecimal> zonas,
        Map<SectorEnum, BigDecimal> sectores
) {
    public static InversionResponse from(InversionEntity inversion) {
        CuentaEntity cuenta = inversion.getCuenta();
        return new InversionResponse(
                inversion.getId(),
                inversion.getNombre(),
                inversion.getCategoria() != null ? inversion.getCategoria().getId() : null,
                inversion.getCategoria() != null ? inversion.getCategoria().getNombreCategoria() : null,
                inversion.getCategoria() != null ? inversion.getCategoria().getColor() : null,
                cuenta != null ? cuenta.getId() : null,
                cuenta != null ? cuenta.getNombreCuenta() : null,
                inversion.getCapitalAportado(),
                inversion.getCapitalTotal(),
                inversion.getPlusvalia(),
                inversion.getPorcentajePlusvalia(),
                inversion.getCodigo(),
                inversion.getCantidad(),
                inversion.getPrecio(),
                inversion.getPrecioFecha(),
                inversion.getPrecioMedio(),
                inversion.isNoCotiza(),
                inversion.isPrecioAutomatico(),
                inversion.getDivisa(),
                Map.copyOf(inversion.getZonas()),
                Map.copyOf(inversion.getSectores())
        );
    }
}
