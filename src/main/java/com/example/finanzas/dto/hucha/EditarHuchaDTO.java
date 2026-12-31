package com.example.finanzas.dto.hucha;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.YearMonth;

public record EditarHuchaDTO(
        @NotBlank(message = "Escribe un nombre") @Size(max = 80, message = "El nombre es demasiado largo") String nombre,
        @NotBlank(message = "Elige una imagen") @Size(max = 20) String imagen,
        @Positive(message = "La meta debe ser mayor que cero") BigDecimal meta,
        YearMonth fechaMeta,
        @PositiveOrZero(message = "La aportación no puede ser negativa") BigDecimal aportacionMes,
        boolean bajaAlGastar
) {
}
