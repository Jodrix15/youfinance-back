package com.example.finanzas.dto.patrimonio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param deDeudas no se puede cambiar después de crearlo. */
public record GrupoDTO(
        @NotBlank(message = "Escribe un nombre") @Size(max = 60, message = "El nombre es demasiado largo") String nombre,
        boolean deDeudas
) {
}
