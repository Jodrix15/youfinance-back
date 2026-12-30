package com.example.finanzas.dto.user;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Se pide la contraseña del administrador para que una sesión suya abierta no baste. */
@Data
public class ContrasenaTemporalRequest {

    @NotBlank(message = "Tu contraseña es obligatoria")
    private String contrasenaAdmin;
}
