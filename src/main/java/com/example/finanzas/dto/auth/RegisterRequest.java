package com.example.finanzas.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank
    @Size(min = 3, max = 30, message = "El usuario debe tener entre 3 y 30 caracteres")
    private String username;

    /** Los requisitos están en PoliticaContrasena. */
    @NotBlank
    private String password;

    /** Sin @NotBlank a propósito: si falta, responde lo mismo que si no es válido. */
    private String invitationCode;

    /** Sin espacios alrededor, igual que al cambiar el nombre en Ajustes. */
    public void setUsername(String username) {
        this.username = username == null ? null : username.trim();
    }
}
