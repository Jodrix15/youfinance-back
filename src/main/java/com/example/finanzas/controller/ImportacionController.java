package com.example.finanzas.controller;

import com.example.finanzas.dto.importacion.ImportacionResponse;
import com.example.finanzas.dto.importacion.ImportarCuentasDTO;
import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.ImportacionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ImportacionController {

    private final ImportacionService service;

    /** Lee el CSV y devuelve sus movimientos para revisarlos. No guarda nada. */
    @PostMapping(path = "/cuenta/{cuentaId}/importacion/lectura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LecturaCsvResponse> leer(@PathVariable Long cuentaId,
                                                   @RequestParam("archivo") MultipartFile archivo,
                                                   @AuthenticationPrincipal UserEntity user) throws IOException {
        return ResponseEntity.ok(service.leer(cuentaId, archivo.getBytes(), user));
    }

    @DeleteMapping("/cuenta/{cuentaId}/importacion/recordadas/{id}")
    public ResponseEntity<Void> olvidar(@PathVariable Long cuentaId, @PathVariable Long id,
                                        @AuthenticationPrincipal UserEntity user) {
        service.olvidar(cuentaId, id, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/cuenta/{cuentaId}/importacion")
    public ResponseEntity<ImportacionResponse> importar(@PathVariable Long cuentaId,
                                                        @Valid @RequestBody ImportarMovimientosDTO dto,
                                                        @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ImportacionResponse(service.importar(cuentaId, dto, user)));
    }

    @PostMapping("/importacion")
    public ResponseEntity<ImportacionResponse> importarVarias(@Valid @RequestBody ImportarCuentasDTO dto,
                                                              @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ImportacionResponse(service.importar(dto, user)));
    }
}
