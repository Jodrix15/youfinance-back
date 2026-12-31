package com.example.finanzas.dto.inversion;

import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse.Motivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Último cierre de un ISIN. Sin precio, el motivo dice por qué. */
public record PrecioEncontradoResponse(BigDecimal precio, LocalDate fecha, Motivo motivo) {
}
