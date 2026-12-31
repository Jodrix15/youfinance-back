package com.example.finanzas.dto.categoria;

import com.example.finanzas.model.CategoriaGrupoEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;

public record GrupoCategoriaResponse(Long id, String nombre, TipoMovimientoEnum tipo) {
    public static GrupoCategoriaResponse from(CategoriaGrupoEntity grupo) {
        return new GrupoCategoriaResponse(grupo.getId(), grupo.getNombre(), grupo.getTipo());
    }
}
