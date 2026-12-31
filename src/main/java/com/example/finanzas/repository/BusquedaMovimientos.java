package com.example.finanzas.repository;

import com.example.finanzas.dto.movimiento.FiltroMovimientos;
import com.example.finanzas.model.TransaccionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Consultas de la lista de movimientos. Las tres aplican los mismos filtros. */
public interface BusquedaMovimientos {

    /**
     * Una página de movimientos. Una transferencia entre cuentas que están las dos
     * en el filtro (o sin filtro de cuenta) sale una sola vez: su apunte de salida.
     * Para ordenar por categoría se usa el alias {@code c.nombreCategoria}.
     */
    Page<TransaccionEntity> buscar(UUID userId, FiltroMovimientos filtro, Pageable pageable);

    /**
     * Totales por tipo del conjunto filtrado (para los KPIs). Devuelve también
     * la fila de TRANSFERENCIA; los consumidores la ignoran porque un traspaso
     * no es ni ingreso ni gasto.
     */
    List<Object[]> resumenPorTipo(UUID userId, FiltroMovimientos filtro);

    /**
     * Por día del conjunto filtrado, entre dos fechas incluidas: número de
     * movimientos e ingresos menos gastos (null si no hay ni unos ni otros).
     */
    List<Object[]> totalesPorDia(UUID userId, FiltroMovimientos filtro, LocalDate desde, LocalDate hasta);
}
