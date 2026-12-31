package com.example.finanzas.controller;

import com.example.finanzas.dto.gasto.ActualizarGasto;
import com.example.finanzas.dto.gasto.ApuntarPagoDTO;
import com.example.finanzas.dto.gasto.CandidatoPagoResponse;
import com.example.finanzas.dto.gasto.CrearGasto;
import com.example.finanzas.dto.gasto.EnlazarPagoDTO;
import com.example.finanzas.dto.gasto.GastoRecurrenteResponse;
import com.example.finanzas.dto.gasto.NuevoPrecioRequest;
import com.example.finanzas.dto.gasto.RecurrentePrecioResponse;
import com.example.finanzas.dto.gasto.ResumenRecurrenteResponse;
import com.example.finanzas.dto.gasto.SugerenciaPagoResponse;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoPagoEnum;
import com.example.finanzas.service.GastoRecurrenteService;
import com.example.finanzas.service.RecurrentePagoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/recurrente")
@RequiredArgsConstructor
public class GastoRecurrenteController {

    private final GastoRecurrenteService service;
    private final RecurrentePagoService pagoService;

    @GetMapping
    public ResponseEntity<List<GastoRecurrenteResponse>> getAllGastosRecurrentes(@AuthenticationPrincipal UserEntity user) {
        List<GastoRecurrenteResponse> gastos = service.getAllGastosRecurrentes(user).stream()
                .map(GastoRecurrenteResponse::from)
                .toList();
        return ResponseEntity.ok(gastos);
    }

    @GetMapping("/resumen")
    public ResponseEntity<ResumenRecurrenteResponse> getResumen(@RequestParam TipoPagoEnum tipo,
                                                                @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(service.getResumen(user, tipo));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GastoRecurrenteResponse> getGastoRecurrente(@PathVariable Long id,
                                                                      @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(GastoRecurrenteResponse.from(service.getGastoRecurrente(id, user)));
    }

    @PostMapping
    public ResponseEntity<GastoRecurrenteResponse> add(@Valid @RequestBody CrearGasto gastoRecurrente,
                                                       @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GastoRecurrenteResponse.from(service.add(gastoRecurrente, user)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@PathVariable Long id,
                                       @AuthenticationPrincipal UserEntity user) {
        service.remove(id, user);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public ResponseEntity<GastoRecurrenteResponse> update(@PathVariable Long id,
                                                          @Valid @RequestBody ActualizarGasto gastoRecurrente,
                                                          @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(GastoRecurrenteResponse.from(service.update(id, gastoRecurrente, user)));
    }

    @PatchMapping("/{id}/precio")
    public ResponseEntity<RecurrentePrecioResponse> registrarNuevoPrecio(@PathVariable Long id,
                                                                         @Valid @RequestBody NuevoPrecioRequest request,
                                                                         @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(
                RecurrentePrecioResponse.from(service.registrarNuevoPrecio(id, request, user)));
    }

    // ── Pagos: el movimiento que paga cada mes ({mes} como 2026-11) ──────────

    /** Gastos sin enlazar que se parecen a los pagos que faltan ese mes. Solo sugiere. */
    @GetMapping("/sugerencias")
    public ResponseEntity<List<SugerenciaPagoResponse>> sugerencias(@RequestParam YearMonth mes,
                                                                    @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(pagoService.sugerencias(mes, user));
    }

    @GetMapping("/{id}/pagos/{mes}/candidatos")
    public ResponseEntity<List<CandidatoPagoResponse>> candidatos(@PathVariable Long id, @PathVariable YearMonth mes,
                                                                  @AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(pagoService.candidatos(id, mes, user));
    }

    /** Apunta el gasto en la cuenta y lo enlaza. */
    @PostMapping("/{id}/pagos")
    public ResponseEntity<GastoRecurrenteResponse> apuntarPago(@PathVariable Long id,
                                                               @Valid @RequestBody ApuntarPagoDTO dto,
                                                               @AuthenticationPrincipal UserEntity user) {
        pagoService.apuntar(id, dto, user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GastoRecurrenteResponse.from(service.getGastoRecurrente(id, user)));
    }

    /** Enlaza un gasto que ya está apuntado. */
    @PutMapping("/{id}/pagos/{mes}")
    public ResponseEntity<GastoRecurrenteResponse> enlazarPago(@PathVariable Long id, @PathVariable YearMonth mes,
                                                               @Valid @RequestBody EnlazarPagoDTO dto,
                                                               @AuthenticationPrincipal UserEntity user) {
        pagoService.enlazar(id, mes, dto.transaccionId(), user);
        return ResponseEntity.ok(GastoRecurrenteResponse.from(service.getGastoRecurrente(id, user)));
    }

    /** Quita el enlace, no el movimiento. */
    @DeleteMapping("/{id}/pagos/{mes}")
    public ResponseEntity<Void> desenlazarPago(@PathVariable Long id, @PathVariable YearMonth mes,
                                               @RequestParam(required = false) Long transaccionId,
                                               @AuthenticationPrincipal UserEntity user) {
        pagoService.desenlazar(id, mes, transaccionId, user);
        return ResponseEntity.noContent().build();
    }
}

   