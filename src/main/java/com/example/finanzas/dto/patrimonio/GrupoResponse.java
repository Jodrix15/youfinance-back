package com.example.finanzas.dto.patrimonio;

/**
 * @param clave  "CORRIENTE", "INVERSION" o "DEUDA" en los que trae la app; "g-5" en los del usuario.
 * @param nombre null en los que trae la app: el texto lo pone el front.
 */
public record GrupoResponse(String clave, Long id, String nombre, boolean deDeudas) {
}
