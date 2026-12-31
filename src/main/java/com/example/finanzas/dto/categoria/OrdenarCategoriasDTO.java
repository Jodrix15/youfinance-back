package com.example.finanzas.dto.categoria;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** Cómo quedan todas las categorías de un tipo: los grupos en orden y, dentro, sus categorías. */
public record OrdenarCategoriasDTO(
        @NotNull TipoMovimientoEnum tipo,
        @NotNull List<@NotNull @Valid Grupo> grupos
) {
    /** {@code grupoId} null = las que no tienen grupo. */
    public record Grupo(Long grupoId, @NotNull List<@NotNull Long> categorias) {}
}
