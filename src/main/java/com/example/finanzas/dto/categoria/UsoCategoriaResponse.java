package com.example.finanzas.dto.categoria;

/**
 * Cuántas cosas usan una categoría.
 *
 * @param soloFamiliaInversion tiene ingresos en cuentas de inversión, así que
 *                             solo puede pasar a otra de la familia Inversión.
 */
public record UsoCategoriaResponse(
        Long categoriaId,
        long movimientos,
        long recurrentes,
        long inversiones,
        long presupuestos,
        boolean soloFamiliaInversion
) {}
