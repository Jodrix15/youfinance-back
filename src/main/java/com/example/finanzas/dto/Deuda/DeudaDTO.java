package com.example.finanzas.dto.Deuda;

import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoDeudaEnum;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public record DeudaDTO(
        @NotBlank(message = "El nombre de la deuda es obligatorio") String nombreDeuda,
        @NotNull(message = "El importe es obligatorio")
        @PositiveOrZero(message = "El importe no puede ser negativo") BigDecimal importe,
        @PositiveOrZero(message = "La cantidad pagada no puede ser negativa") BigDecimal cantidadPagada,
        @NotBlank(message = "El acreedor es obligatorio") String acreedor,
        @NotNull(message = "La frecuencia es obligatoria") FrecuenciaEnum frecuencia,
        @NotNull(message = "La cuota es obligatoria")
        @PositiveOrZero(message = "La cuota no puede ser negativa") BigDecimal cuota,
        @PositiveOrZero(message = "El interés no puede ser negativo") BigDecimal interes,
        LocalDate fechaInicio,
        LocalDate fechaVencimiento,
        TipoDeudaEnum tipo
) {
    public DeudaDTO {
        if (cantidadPagada == null) {
            cantidadPagada = BigDecimal.ZERO;
        }
    }

    @AssertTrue(message = "La cantidad pagada no puede superar el total de la deuda (importe más intereses)")
    public boolean isCantidadPagadaValida() {
        if (importe == null || cantidadPagada == null) {
            return true; // otras validaciones ya cubren los nulos
        }
        // Los intereses también se pagan: el tope es el mismo total que calcula
        // DeudaEntity.getImporteTotal, no el importe a secas.
        BigDecimal intereses = interes == null
                ? BigDecimal.ZERO
                : importe.multiply(interes).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return cantidadPagada.compareTo(importe.add(intereses)) <= 0;
    }

    @AssertTrue(message = "La fecha de inicio no puede ser posterior al vencimiento")
    public boolean isFechasValidas() {
        if (fechaInicio == null || fechaVencimiento == null) {
            return true;
        }
        return !fechaInicio.isAfter(fechaVencimiento);
    }
}
