package com.example.finanzas.config;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Requisitos de una contraseña NUEVA (registro y cambio). Las que ya existen siguen
 * sirviendo para entrar. Se pide longitud y no símbolos raros, que solo llevan a
 * contraseñas previsibles del tipo "Verano2026!".
 *
 * El front repite el mínimo en src/lib/contrasena.ts: si cambia aquí, cambia allí.
 */
public final class PoliticaContrasena {

    public static final int MINIMO = 10;

    /** BCrypt solo mira los primeros 72 bytes (una letra con tilde ocupa dos). */
    private static final int MAXIMO_BYTES = 72;

    /** Las más usadas que pasan el mínimo de longitud. */
    private static final Set<String> COMUNES = Set.of(
            "1234567890", "0123456789", "0987654321", "12345678910", "123456789a", "a123456789",
            "1q2w3e4r5t", "1qaz2wsx3edc", "qwertyuiop", "qwerty12345", "qwerty123456", "asdfghjkl1",
            "password12", "password123", "password1234", "contraseña", "contrasena",
            "contraseña1", "contrasena1", "contraseña123", "contrasena123", "administrador",
            "iloveyou123", "youfinance", "youfinance1", "youfinance123", "finanzas123");

    private PoliticaContrasena() {
    }

    public static void exigirValida(String contrasena, String username) {
        if (contrasena == null || contrasena.length() < MINIMO) {
            throw new IllegalArgumentException(
                    "La nueva contraseña debe tener al menos " + MINIMO + " caracteres");
        }
        if (contrasena.getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES) {
            throw new IllegalArgumentException("La nueva contraseña es demasiado larga");
        }
        String minusculas = contrasena.toLowerCase(Locale.ROOT);
        boolean unSoloCaracter = minusculas.chars().distinct().count() == 1;
        if (unSoloCaracter || COMUNES.contains(minusculas)) {
            throw new IllegalArgumentException("La nueva contraseña es demasiado fácil de adivinar");
        }
        if (minusculas.contains(username.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("La nueva contraseña no puede contener tu nombre de usuario");
        }
    }
}
