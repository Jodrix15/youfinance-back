package com.example.finanzas.controller;

import com.example.finanzas.dto.prestamo.CobroDTO;
import com.example.finanzas.dto.prestamo.PrestamoDTO;
import com.example.finanzas.dto.prestamo.PrestamoResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.PrestamoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Me deben: dinero prestado o pagado por otros. */
@RestController
@RequestMapping("/api/prestamo")
@RequiredArgsConstructor
public class PrestamoController {

    private final PrestamoService service;

    @GetMapping
    public ResponseEntity<List<PrestamoResponse>> todos(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.getTodos(user));
    }

    @PostMapping
    public ResponseEntity<PrestamoResponse> crear(@Valid @RequestBody PrestamoDTO dto,
                                                  @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(dto, user));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PrestamoResponse> editar(@PathVariable Long id, @Valid @RequestBody PrestamoDTO dto,
                                                   @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.editar(id, dto, user));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> borrar(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.borrar(id, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/cobro")
    public ResponseEntity<PrestamoResponse> cobrar(@PathVariable Long id, @Valid @RequestBody CobroDTO dto,
                                                   @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.cobrar(id, dto, user));
    }

    /** El ingreso se queda, pero deja de ser la devolución. */
    @DeleteMapping("/{id}/cobro/{transaccionId}")
    public ResponseEntity<PrestamoResponse> soltarCobro(@PathVariable Long id, @PathVariable Long transaccionId,
                                                        @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.soltarCobro(id, transaccionId, user));
    }

    @PostMapping("/{id}/perdido")
    public ResponseEntity<PrestamoResponse> darPorPerdido(@PathVariable Long id,
                                                          @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.marcarPerdido(id, true, user));
    }

    @DeleteMapping("/{id}/perdido")
    public ResponseEntity<PrestamoResponse> volverAEsperarlo(@PathVariable Long id,
                                                             @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.marcarPerdido(id, false, user));
    }
}
