package com.example.finanzas.controller;

import com.example.finanzas.dto.user.ContrasenaTemporalRequest;
import com.example.finanzas.dto.user.ContrasenaTemporalResponse;
import com.example.finanzas.dto.user.UsuarioResponse;
import com.example.finanzas.service.security.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Solo administrador: SecurityConfig protege todo /api/admin. */
@RestController
@RequestMapping("/api/admin/usuarios")
@RequiredArgsConstructor
public class AdminUsuariosController {

    private final UserService userService;

    @GetMapping
    public ResponseEntity<List<UsuarioResponse>> listar() {
        return ResponseEntity.ok(userService.listarUsuarios());
    }

    /** Para quien ha olvidado la suya: sustituye su contraseña y cierra sus sesiones. */
    @PostMapping("/{id}/contrasena-temporal")
    public ResponseEntity<ContrasenaTemporalResponse> contrasenaTemporal(
            @PathVariable UUID id,
            @Valid @RequestBody ContrasenaTemporalRequest request,
            @AuthenticationPrincipal UserDetails principal) {
        return ResponseEntity.ok(new ContrasenaTemporalResponse(
                userService.ponerContrasenaTemporal(id, principal.getUsername(), request.getContrasenaAdmin())));
    }
}
