package com.example.finanzas.dto.user;

import com.example.finanzas.model.UserEntity;

import java.util.UUID;

/** Lo justo para que el administrador elija a quién ayudar: ningún dato económico. */
public record UsuarioResponse(UUID id, String username, String role) {

    public static UsuarioResponse from(UserEntity user) {
        return new UsuarioResponse(user.getId(), user.getUsername(), user.getRole().name());
    }
}
