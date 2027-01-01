package com.example.finanzas.controller;

import com.example.finanzas.dto.movimiento.BorrarMovimientosDTO;
import com.example.finanzas.dto.movimiento.EditarMovimientosDTO;
import com.example.finanzas.dto.movimiento.FiltroMovimientos;
import com.example.finanzas.dto.movimiento.MovimientoResponse;
import com.example.finanzas.dto.movimiento.MovimientosPageResponse;
import com.example.finanzas.dto.movimiento.PartirMovimientoDTO;
import com.example.finanzas.dto.prestamo.RepartirGastoDTO;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.MovimientoService;
import com.example.finanzas.service.PrestamoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/transacciones")
@RequiredArgsConstructor
public class TransaccionController {

    private final MovimientoService movimientoService;
    private final CuentaService cuentaService;
    private final PrestamoService prestamoService;

    /**
     * Histórico global paginado, filtrable (tipo, cuentas, categorías,
     * fechas, importe y texto; varios valores separados por comas) y ordenable
     * (p. ej. ?sort=importe,desc). Incluye el resumen de totales del filtro.
     * Sin cuenta, cada transferencia sale una vez, como salida de su cuenta de origen.
     */
    @GetMapping
    public ResponseEntity<MovimientosPageResponse> buscar(
            @AuthenticationPrincipal UserEntity user,
            FiltroMovimientos filtro,
            @PageableDefault(size = 20, sort = "fechaTransaccion", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(movimientoService.buscar(user, filtro, pageable));
    }

    /** Todos los movimientos del usuario en una sola consulta (para agregados). */
    @GetMapping("/todas")
    public ResponseEntity<List<MovimientoResponse>> todas(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(movimientoService.getTodas(user));
    }

    /** Cambia a la vez los campos que lleguen en uno o varios movimientos. */
    @PatchMapping
    public ResponseEntity<Void> editar(@Valid @RequestBody EditarMovimientosDTO cambios,
                                       @AuthenticationPrincipal UserEntity user) {
        cuentaService.editarMovimientos(cambios, user);
        return ResponseEntity.noContent().build();
    }

    /** Reparte un movimiento entre varias categorías, sin cambiar lo que suma. */
    @PostMapping("/{id}/partes")
    public ResponseEntity<Void> partir(@PathVariable Long id,
                                       @Valid @RequestBody PartirMovimientoDTO dto,
                                       @AuthenticationPrincipal UserEntity user) {
        cuentaService.partirMovimiento(id, dto.partes(), user);
        return ResponseEntity.noContent().build();
    }

    /** Apunta quién debe parte de un gasto. */
    @PostMapping("/{id}/prestamos")
    public ResponseEntity<Void> repartirGasto(@PathVariable Long id,
                                              @Valid @RequestBody RepartirGastoDTO dto,
                                              @AuthenticationPrincipal UserEntity user) {
        prestamoService.repartirGasto(id, dto.personas(), user);
        return ResponseEntity.noContent().build();
    }

    /** Borra uno o varios movimientos. Es un POST porque los ids van en el cuerpo. */
    @PostMapping("/borrado")
    public ResponseEntity<Void> borrar(@Valid @RequestBody BorrarMovimientosDTO dto,
                                       @AuthenticationPrincipal UserEntity user) {
        cuentaService.borrarMovimientos(dto.ids(), user);
        return ResponseEntity.noContent().build();
    }
}
