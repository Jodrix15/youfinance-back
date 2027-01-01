package com.example.finanzas.dto.cuenta;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.dto.prestamo.PersonaDebeDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param categoriaId    obligatorio salvo en TRANSFERENCIA, donde debe venir vacío.
 * @param cuentaDestinoId obligatorio solo en TRANSFERENCIA; debe ser distinto de la cuenta origen.
 *                        La coherencia entre tipo, categoría y destino se valida en el servicio,
 *                        que es donde se puede comprobar la propiedad de la cuenta destino.
 * @param cuentaId       solo al editar: cuenta a la que se cambia el movimiento. Null = se queda donde está.
 * @param inversionId    posición que ha dado este dividendo o interés; solo en ingresos de su cuenta de
 *                       inversión. Null = no cambia; 0 = se quita.
 * @param huchaId        hucha de la misma cuenta con la que se paga un gasto. Null = no cambia; 0 = se quita.
 * @param deben          solo al crear un gasto: quién debe una parte de él.
 */
public record TransaccionDTO(
        @NotNull(message = "El tipo de movimiento es obligatorio") TipoMovimientoEnum tipoMovimiento,
        Long categoriaId,
        Long cuentaDestinoId,
        @NotNull(message = "El importe es obligatorio")
        @Positive(message = "El importe debe ser mayor que cero") BigDecimal importe,
        String descripcion,
        @NotNull(message = "La fecha es obligatoria") LocalDate fecha,
        Long cuentaId,
        Long inversionId,
        Long huchaId,
        @Size(max = 30) List<@Valid PersonaDebeDTO> deben
) {
    public TransaccionDTO(TipoMovimientoEnum tipoMovimiento, Long categoriaId, Long cuentaDestinoId,
                          BigDecimal importe, String descripcion, LocalDate fecha, Long cuentaId,
                          Long inversionId, Long huchaId) {
        this(tipoMovimiento, categoriaId, cuentaDestinoId, importe, descripcion, fecha, cuentaId, inversionId, huchaId, null);
    }

    public TransaccionDTO(TipoMovimientoEnum tipoMovimiento, Long categoriaId, Long cuentaDestinoId,
                          BigDecimal importe, String descripcion, LocalDate fecha, Long cuentaId) {
        this(tipoMovimiento, categoriaId, cuentaDestinoId, importe, descripcion, fecha, cuentaId, null, null);
    }

    public TransaccionDTO(TipoMovimientoEnum tipoMovimiento, Long categoriaId, Long cuentaDestinoId,
                          BigDecimal importe, String descripcion, LocalDate fecha) {
        this(tipoMovimiento, categoriaId, cuentaDestinoId, importe, descripcion, fecha, null);
    }
}
