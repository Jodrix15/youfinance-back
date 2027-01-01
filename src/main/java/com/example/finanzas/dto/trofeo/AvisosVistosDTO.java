package com.example.finanzas.dto.trofeo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Los trofeos y el rango que salían en el aviso que se acaba de enseñar. */
public record AvisosVistosDTO(@NotNull @Size(max = 100) List<@NotNull String> trofeos, @Min(1) @Max(10) int nivel) {
}
