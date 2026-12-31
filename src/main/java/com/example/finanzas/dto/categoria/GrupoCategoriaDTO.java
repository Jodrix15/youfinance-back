package com.example.finanzas.dto.categoria;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record GrupoCategoriaDTO(
        @NotBlank @Size(max = 40) String nombre,
        // Solo cuenta al crearlo: después no cambia.
        @NotNull TipoMovimientoEnum tipo
) {}
