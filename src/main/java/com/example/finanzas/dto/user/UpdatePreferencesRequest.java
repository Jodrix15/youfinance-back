package com.example.finanzas.dto.user;

import com.example.finanzas.model.enums.MonedaEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UpdatePreferencesRequest {

    @NotNull(message = "La moneda es obligatoria")
    private MonedaEnum moneda;

    @NotBlank(message = "El idioma es obligatorio")
    @Pattern(regexp = "es|ca|en", message = "Idioma no disponible: usa es, ca o en")
    private String idioma;
}
