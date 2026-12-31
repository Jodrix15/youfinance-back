package com.example.finanzas.dto.inversion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Precio de una posición cada día del periodo; null = ese día no se sabía. */
public record PreciosResponse(List<LocalDate> fechas, List<BigDecimal> precios) {
}
