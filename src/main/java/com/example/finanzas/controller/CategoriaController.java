package com.example.finanzas.controller;

import com.example.finanzas.dto.categoria.CategoriaResponse;
import com.example.finanzas.dto.categoria.CrearCategoria;
import com.example.finanzas.dto.categoria.GrupoCategoriaDTO;
import com.example.finanzas.dto.categoria.GrupoCategoriaResponse;
import com.example.finanzas.dto.categoria.OrdenarCategoriasDTO;
import com.example.finanzas.dto.categoria.UsoCategoriaResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.CategoriaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categoria")
@RequiredArgsConstructor
public class CategoriaController {

    private final CategoriaService service;

    @GetMapping
    public ResponseEntity<List<CategoriaResponse>> listar(@AuthenticationPrincipal UserEntity user) {
        List<CategoriaResponse> respuesta = service.listar(user).stream()
                .map(CategoriaResponse::from)
                .toList();
        return ResponseEntity.ok(respuesta);
    }

    @GetMapping("/usos")
    public ResponseEntity<List<UsoCategoriaResponse>> usos(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.usos(user));
    }

    @GetMapping("/grupos")
    public ResponseEntity<List<GrupoCategoriaResponse>> grupos(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.listarGrupos(user).stream().map(GrupoCategoriaResponse::from).toList());
    }

    @PostMapping("/grupos")
    public ResponseEntity<GrupoCategoriaResponse> crearGrupo(@Valid @RequestBody GrupoCategoriaDTO dto,
                                                             @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GrupoCategoriaResponse.from(service.crearGrupo(dto, user)));
    }

    @PutMapping("/grupos/{id}")
    public ResponseEntity<GrupoCategoriaResponse> renombrarGrupo(@PathVariable Long id,
                                                                 @Valid @RequestBody GrupoCategoriaDTO dto,
                                                                 @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(GrupoCategoriaResponse.from(service.renombrarGrupo(id, dto, user)));
    }

    @DeleteMapping("/grupos/{id}")
    public ResponseEntity<Void> eliminarGrupo(@PathVariable Long id,
                                              @AuthenticationPrincipal UserEntity user) {
        service.eliminarGrupo(id, user);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/orden")
    public ResponseEntity<Void> ordenar(@Valid @RequestBody OrdenarCategoriasDTO dto,
                                        @AuthenticationPrincipal UserEntity user) {
        service.ordenar(dto, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<CategoriaResponse> crear(@Valid @RequestBody CrearCategoria dto,
                                                   @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CategoriaResponse.from(service.crear(dto, user)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoriaResponse> actualizar(@PathVariable Long id,
                                                        @Valid @RequestBody CrearCategoria dto,
                                                        @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(CategoriaResponse.from(service.actualizar(id, dto, user)));
    }

    /** Con {@code destinoId}, lo que usa la categoría pasa antes a esa otra. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id,
                                         @RequestParam(required = false) Long destinoId,
                                         @AuthenticationPrincipal UserEntity user) {
        service.eliminar(id, destinoId, user);
        return ResponseEntity.noContent().build();
    }
}
   