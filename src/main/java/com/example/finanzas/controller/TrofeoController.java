package com.example.finanzas.controller;

import com.example.finanzas.dto.rango.RangoResponse;
import com.example.finanzas.dto.trofeo.AvisosVistosDTO;
import com.example.finanzas.dto.trofeo.TrofeosResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.TrofeoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class TrofeoController {

    private final TrofeoService trofeoService;

    @GetMapping("/api/trofeos")
    public ResponseEntity<TrofeosResponse> getTrofeos(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(trofeoService.getTrofeos(user));
    }

    /** El usuario ya ha visto el aviso: no se le vuelve a enseñar, tampoco en otro dispositivo. */
    @PostMapping("/api/trofeos/vistos")
    public ResponseEntity<Void> marcarVistos(@Valid @RequestBody AvisosVistosDTO dto,
                                             @AuthenticationPrincipal UserEntity user) {
        trofeoService.marcarVistos(dto, user);
        return ResponseEntity.noContent().build();
    }

    /** Rango actual y progreso hacia el siguiente (barra lateral). */
    @GetMapping("/api/rango")
    public ResponseEntity<RangoResponse> getRango(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(trofeoService.getRango(user));
    }
}
