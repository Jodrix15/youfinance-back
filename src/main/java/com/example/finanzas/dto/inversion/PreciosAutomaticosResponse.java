package com.example.finanzas.dto.inversion;

import java.util.List;

/**
 * @param activo       si este usuario tiene precios automáticos.
 * @param actualizadas posiciones a las que se les acaba de cambiar el precio.
 * @param disponible   false si el proveedor no ha respondido o ya no quedan consultas hoy.
 * @param sinPrecio    posiciones que siguen con el precio a mano, y por qué.
 */
public record PreciosAutomaticosResponse(boolean activo, int actualizadas, boolean disponible, List<SinPrecio> sinPrecio) {

    public enum Motivo { SIN_ISIN, NO_ENCONTRADO, OTRA_DIVISA, MUY_DISTINTO }

    public record SinPrecio(Long inversionId, Motivo motivo) {
    }
}
