package com.example.finanzas.dto.importacion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ImportarMovimientosDTO(
        @NotEmpty(message = "No hay movimientos que importar")
        @Size(max = 5000, message = "Demasiados movimientos de una vez")
        List<@NotNull @Valid Linea> movimientos
) {
    /**
     * Lleva una sola cosa: categoría, la otra cuenta (transferencia) o una hucha de la
     * cuenta, que ya existe o se crea en la misma importación, (el dinero no sale de ella: entra o sale de lo apartado).
     *
     * @param importe con signo: negativo es un gasto y positivo un ingreso.
     * @param parejaId gasto o ingreso de la otra cuenta que era la otra mitad: deja su sitio a la transferencia.
     * @param recordar esta descripción será siempre una transferencia con {@code otraCuentaId}.
     */
    public record Linea(
            @NotNull(message = "La fecha es obligatoria") LocalDate fecha,
            @NotNull(message = "El importe es obligatorio") BigDecimal importe,
            @Size(max = 255, message = "La descripción es demasiado larga") String descripcion,
            Long categoriaId,
            Long otraCuentaId,
            Long huchaId,
            @Size(max = 80, message = "El nombre de la hucha es demasiado largo") String huchaNueva,
            Long parejaId,
            Boolean recordar
    ) {
    }
}
