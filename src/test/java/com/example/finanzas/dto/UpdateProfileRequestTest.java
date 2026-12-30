package com.example.finanzas.dto;

import com.example.finanzas.dto.user.UpdateProfileRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateProfileRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void admiteUnaImagenOQuitarla() {
        assertThat(valida("data:image/png;base64,iVBORw0KGgo=")).isTrue();
        assertThat(valida("data:image/jpeg;base64," + "A".repeat(2_800_000))).isTrue();
        assertThat(valida("")).isTrue();
        assertThat(valida(null)).isTrue();
    }

    @Test
    void rechazaLoQueNoEsUnaImagenYLasDemasiadoGrandes() {
        assertThat(valida("https://ejemplo.com/rastreo.png")).isFalse();
        assertThat(valida("data:text/html;base64,PGI+")).isFalse();
        assertThat(valida("data:image/png;base64," + "A".repeat(3_000_000))).isFalse();
    }

    private boolean valida(String foto) {
        UpdateProfileRequest peticion = new UpdateProfileRequest();
        peticion.setUsername("ana");
        peticion.setFotoPerfil(foto);
        return validator.validate(peticion).isEmpty();
    }
}
