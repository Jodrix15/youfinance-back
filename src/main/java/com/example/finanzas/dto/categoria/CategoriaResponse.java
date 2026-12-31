package com.example.finanzas.dto.categoria;

import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.enums.OrigenIngresoEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;

public record CategoriaResponse(
        Long id,
        String nombre,
        TipoMovimientoEnum tipo,
        OrigenIngresoEnum origenIngreso,
        String color,
        // Null si no está en ningún grupo.
        Long grupoId,
        String grupoNombre,
        String icono
) {
    public static CategoriaResponse from(CategoriaEntity categoria) {
        return new CategoriaResponse(
                categoria.getId(),
                categoria.getNombreCategoria(),
                categoria.getTipo(),
                categoria.getOrigenIngreso(),
                categoria.getColor(),
                categoria.getGrupo() != null ? categoria.getGrupo().getId() : null,
                categoria.getGrupo() != null ? categoria.getGrupo().getNombre() : null,
                categoria.getIcono()
        );
    }
}
