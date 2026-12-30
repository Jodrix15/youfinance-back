package com.example.finanzas.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvitacionRegistroTests {

    @Test
    void sinCodigoConfiguradoElRegistroEstaCerrado() {
        InvitacionRegistro cerrado = new InvitacionRegistro("  ");
        for (String recibido : new String[]{null, "", "  ", "loquesea"}) {
            assertThatThrownBy(() -> cerrado.exigirValida(recibido))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void rechazaCodigoAusenteODistinto() {
        InvitacionRegistro abierto = new InvitacionRegistro("codigo-largo");
        for (String recibido : new String[]{null, "", "codigo", "CODIGO-LARGO"}) {
            assertThatThrownBy(() -> abierto.exigirValida(recibido))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void aceptaElCodigoCorrecto() {
        assertThatCode(() -> new InvitacionRegistro("codigo-largo").exigirValida(" codigo-largo "))
                .doesNotThrowAnyException();
    }
}
