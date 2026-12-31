package com.example.finanzas.dto.cuenta;

/** @param cuentaDestinoId a qué cuenta pasa el saldo. Null si ya está a 0. */
public record CerrarCuentaDTO(Long cuentaDestinoId) {
}
