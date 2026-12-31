package com.example.finanzas.dto.hucha;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** @param ids todas las huchas sin archivar, en el orden nuevo. */
public record OrdenHuchasDTO(@NotNull List<@NotNull Long> ids) {
}
