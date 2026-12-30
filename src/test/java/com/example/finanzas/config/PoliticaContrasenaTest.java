package com.example.finanzas.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PoliticaContrasenaTest {

    @ParameterizedTest
    @ValueSource(strings = {"nuevecara", "1234567890", "PASSWORD123", "zzzzzzzzzzzz", "clave-ANA-2026"})
    void rechazaLasCortasLasComunesYLasQueLlevanElUsuario(String contrasena) {
        assertThatThrownBy(() -> PoliticaContrasena.exigirValida(contrasena, "ana"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elMaximoSeMideEnBytesPorqueBcryptCortaAhi() {
        // 37 eñes son 74 bytes.
        assertThatThrownBy(() -> PoliticaContrasena.exigirValida("a" + "ñ".repeat(37), "luis"))
                .hasMessageContaining("demasiado larga");
        assertThatCode(() -> PoliticaContrasena.exigirValida("a" + "ñ".repeat(35), "luis"))
                .doesNotThrowAnyException();
    }

    @Test
    void aceptaUnaFraseLarga() {
        assertThatCode(() -> PoliticaContrasena.exigirValida("gato verde lunes", "ana"))
                .doesNotThrowAnyException();
    }
}
