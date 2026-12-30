package com.example.finanzas.dto.user;

/** Única vez que se ve la contraseña: en la base de datos solo queda su hash. */
public record ContrasenaTemporalResponse(String contrasena) {
}
