package com.example.finanzas.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Actualización de datos de perfil. La foto viaja como data URL base64
 * (o null/"" para eliminarla). El email es opcional.
 */
@Data
public class UpdateProfileRequest {

    @NotBlank
    @Size(min = 3, max = 30, message = "El usuario debe tener entre 3 y 30 caracteres")
    private String username;

    @Email(message = "El email no es válido")
    @Size(max = 255, message = "El email es demasiado largo")
    private String email;

    /** El front admite fotos de 2 MB, que en base64 ocupan un tercio más. */
    @Size(max = 3_000_000, message = "La foto no puede superar 2 MB")
    @Pattern(regexp = "|data:image/[a-z0-9.+-]+;base64,[A-Za-z0-9+/=]+", message = "La foto debe ser una imagen")
    private String fotoPerfil;
}
