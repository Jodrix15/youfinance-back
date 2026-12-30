package com.example.finanzas.dto.user;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChangePasswordRequest {

    @NotBlank(message = "La contraseña actual es obligatoria")
    private String currentPassword;

    /** Los requisitos están en PoliticaContrasena. */
    @NotBlank(message = "La nueva contraseña es obligatoria")
    private String newPassword;
}
