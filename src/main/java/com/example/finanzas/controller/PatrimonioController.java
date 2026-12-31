package com.example.finanzas.controller;

import com.example.finanzas.dto.patrimonio.*;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.PatrimonioService;
import com.example.finanzas.service.PatrimonioService.Paso;
import com.example.finanzas.service.PatrimonioService.Rango;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/patrimonio")
@RequiredArgsConstructor
public class PatrimonioController {

    private final PatrimonioService service;

    @GetMapping
    public ResponseEntity<PatrimonioResponse> getActual(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.getActual(user));
    }

    @GetMapping("/evolucion")
    public ResponseEntity<EvolucionResponse> getEvolucion(@RequestParam(defaultValue = "M1") Rango rango,
                                                          @RequestParam(defaultValue = "AUTO") Paso paso,
                                                          @RequestParam(required = false) Set<String> solo,
                                                          @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.getEvolucion(user, rango, paso, solo == null ? Set.of() : solo));
    }

    @PatchMapping("/elementos/{clave}")
    public ResponseEntity<Void> cambiarElemento(@PathVariable String clave,
                                                @Valid @RequestBody CambiarElementoDTO dto,
                                                @AuthenticationPrincipal UserEntity user) {
        service.cambiarElemento(clave, dto, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/elementos/{clave}/valores")
    public ResponseEntity<List<ValorMesResponse>> getValores(@PathVariable String clave,
                                                             @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.getValores(clave, user));
    }

    @PutMapping("/elementos/{clave}/valores")
    public ResponseEntity<List<ValorMesResponse>> corregirValores(@PathVariable String clave,
                                                                  @Valid @RequestBody CorregirValoresDTO dto,
                                                                  @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.corregirValores(clave, dto, user));
    }

    @PostMapping("/grupos")
    public ResponseEntity<GrupoResponse> crearGrupo(@Valid @RequestBody GrupoDTO dto,
                                                    @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearGrupo(dto, user));
    }

    @PutMapping("/grupos/{id}")
    public ResponseEntity<GrupoResponse> renombrarGrupo(@PathVariable Long id,
                                                        @Valid @RequestBody GrupoDTO dto,
                                                        @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.renombrarGrupo(id, dto, user));
    }

    @DeleteMapping("/grupos/{id}")
    public ResponseEntity<Void> borrarGrupo(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.borrarGrupo(id, user);
        return ResponseEntity.noContent().build();
    }
}
