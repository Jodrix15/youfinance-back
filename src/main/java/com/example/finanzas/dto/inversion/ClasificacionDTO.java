package com.example.finanzas.dto.inversion;

import com.example.finanzas.model.enums.DivisaEnum;
import com.example.finanzas.model.enums.SectorEnum;
import com.example.finanzas.model.enums.ZonaEnum;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Divisa, zonas y sectores de una posición. Sustituye a lo que hubiera.
 *
 * @param divisa   null = sin indicar.
 * @param zonas    porcentaje de cada una; pueden sumar menos de 100, o algo más por los redondeos de la ficha. Null = ninguna indicada.
 * @param sectores igual que las zonas.
 */
public record ClasificacionDTO(
        DivisaEnum divisa,
        Map<ZonaEnum, BigDecimal> zonas,
        Map<SectorEnum, BigDecimal> sectores
) {}
