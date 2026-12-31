package com.example.finanzas.controller;

import com.example.finanzas.dto.hucha.ActividadHuchaResponse;
import com.example.finanzas.dto.hucha.AsignarDineroDTO;
import com.example.finanzas.dto.hucha.CrearHuchasDTO;
import com.example.finanzas.dto.hucha.CuentaParaHuchasDTO;
import com.example.finanzas.dto.hucha.EditarHuchaDTO;
import com.example.finanzas.dto.hucha.MovimientoDeHuchaResponse;
import com.example.finanzas.dto.hucha.OrdenHuchasDTO;
import com.example.finanzas.dto.hucha.ResumenHuchasResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.HuchaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hucha")
@RequiredArgsConstructor
public class HuchaController {

    private final HuchaService service;

    @GetMapping
    public ResumenHuchasResponse resumen(@AuthenticationPrincipal UserEntity user) {
        return service.resumen(user);
    }

    @GetMapping("/{id}/actividad")
    public ActividadHuchaResponse actividad(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        return service.actividad(id, user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResumenHuchasResponse crear(@Valid @RequestBody CrearHuchasDTO dto, @AuthenticationPrincipal UserEntity user) {
        service.crear(dto, user);
        return service.resumen(user);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable Long id, @Valid @RequestBody EditarHuchaDTO dto,
                       @AuthenticationPrincipal UserEntity user) {
        service.editar(id, dto, user);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void borrar(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.borrar(id, user);
    }

    @PutMapping("/orden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ordenar(@Valid @RequestBody OrdenHuchasDTO dto, @AuthenticationPrincipal UserEntity user) {
        service.ordenar(dto.ids(), user);
    }

    @PostMapping("/{id}/archivo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archivar(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.archivar(id, user);
    }

    @DeleteMapping("/{id}/archivo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recuperar(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.recuperar(id, user);
    }

    @PostMapping("/asignacion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void asignar(@Valid @RequestBody AsignarDineroDTO dto, @AuthenticationPrincipal UserEntity user) {
        service.asignar(dto, user);
    }

    @DeleteMapping("/movimiento/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void borrarMovimiento(@PathVariable Long id, @AuthenticationPrincipal UserEntity user) {
        service.borrarMovimiento(id, user);
    }

    @GetMapping("/cuenta/{cuentaId}/movimientos")
    public List<MovimientoDeHuchaResponse> movimientosDeCuenta(@PathVariable Long cuentaId,
                                                               @AuthenticationPrincipal UserEntity user) {
        return service.movimientosDeCuenta(cuentaId, user);
    }

    @PutMapping("/cuenta/{cuentaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void usarCuenta(@PathVariable Long cuentaId, @RequestBody CuentaParaHuchasDTO dto,
                           @AuthenticationPrincipal UserEntity user) {
        service.usarCuenta(cuentaId, dto.paraHuchas(), user);
    }
}
