package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.gasto.ApuntarPagoDTO;
import com.example.finanzas.dto.gasto.CandidatoPagoResponse;
import com.example.finanzas.dto.gasto.SugerenciaPagoResponse;
import com.example.finanzas.model.Gastos.GastoRecurrenteEntity;
import com.example.finanzas.model.Gastos.RecurrentePagoEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.RecurrentePagoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.GastoRecurrenteService;
import com.example.finanzas.service.RecurrentePagoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RecurrentePagoServiceImpl implements RecurrentePagoService {

    private final RecurrentePagoRepository repository;
    private final TransaccionRepository transaccionRepository;
    private final GastoRecurrenteService recurrenteService;
    private final CuentaService cuentaService;

    @Override
    @Transactional
    public void apuntar(Long recurrenteId, ApuntarPagoDTO dto, UserEntity user) {
        GastoRecurrenteEntity gasto = recurrenteService.getGastoRecurrente(recurrenteId, user);
        comprobarMesLibre(gasto, dto.mes());
        String descripcion = dto.descripcion() == null || dto.descripcion().isBlank()
                ? gasto.getNombre()
                : dto.descripcion().strip();
        // CuentaService comprueba la cuenta y la categoría, igual que al apuntar a mano.
        TransaccionEntity movimiento = cuentaService.addTransaccionToCuenta(dto.cuentaId(), new TransaccionDTO(
                TipoMovimientoEnum.GASTO,
                dto.categoriaId() != null ? dto.categoriaId() : gasto.getCategoria().getId(),
                null, dto.importe(), descripcion, dto.fecha()), user);
        guardar(gasto, dto.mes(), movimiento);
    }

    @Override
    @Transactional
    public void enlazar(Long recurrenteId, YearMonth mes, Long transaccionId, UserEntity user) {
        GastoRecurrenteEntity gasto = recurrenteService.getGastoRecurrente(recurrenteId, user);
        TransaccionEntity movimiento = transaccionRepository.findById(transaccionId)
                .orElseThrow(() -> new EntityNotFoundException("Ese movimiento ya no existe"));
        if (!movimiento.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a este movimiento");
        }
        comprobarMesLibre(gasto, mes);
        if (repository.findByTransaccionId(transaccionId).isPresent()) {
            throw new IllegalStateException("Ese movimiento ya es el pago de otro mes o de otro recurrente");
        }
        guardar(gasto, mes, movimiento);
    }

    @Override
    @Transactional
    public void desenlazar(Long recurrenteId, YearMonth mes, Long transaccionId, UserEntity user) {
        recurrenteService.getGastoRecurrente(recurrenteId, user); // valida existencia y propiedad
        repository.findByGastoRecurrenteIdAndMes(recurrenteId, mes.atDay(1)).stream()
                .filter(p -> transaccionId == null || p.getTransaccion().getId().equals(transaccionId))
                .forEach(repository::delete);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CandidatoPagoResponse> candidatos(Long recurrenteId, YearMonth mes, UserEntity user) {
        GastoRecurrenteEntity gasto = recurrenteService.getGastoRecurrente(recurrenteId, user);
        return gastosSinEnlazar(mes, user).stream()
                .map(t -> ParecidoPago.entre(gasto, mes, t))
                .sorted(ParecidoPago.MEJOR_PRIMERO)
                .map(p -> CandidatoPagoResponse.from(p.movimiento(), p.sugerido()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SugerenciaPagoResponse> sugerencias(YearMonth mes, UserEntity user) {
        List<GastoRecurrenteEntity> sinPagar = recurrenteService.getAllGastosRecurrentes(user).stream()
                .filter(g -> !g.getPagos().containsKey(mes) && g.getCobroEnMes(mes).isPresent())
                .toList();
        if (sinPagar.isEmpty()) {
            return List.of();
        }
        List<TransaccionEntity> gastos = gastosSinEnlazar(mes, user);
        List<ParecidoPago> parejas = sinPagar.stream()
                .flatMap(g -> gastos.stream().map(t -> ParecidoPago.entre(g, mes, t)))
                .filter(ParecidoPago::sugerido)
                .sorted(ParecidoPago.MEJOR_PRIMERO)
                .toList();
        // Un movimiento no se sugiere para dos recurrentes: se queda con el que más se le parece.
        Set<Long> recurrentes = new HashSet<>();
        Set<Long> movimientos = new HashSet<>();
        List<SugerenciaPagoResponse> sugerencias = new ArrayList<>();
        for (ParecidoPago p : parejas) {
            Long recurrente = p.recurrente().getId();
            Long movimiento = p.movimiento().getId();
            if (recurrentes.contains(recurrente) || movimientos.contains(movimiento)) {
                continue;
            }
            recurrentes.add(recurrente);
            movimientos.add(movimiento);
            sugerencias.add(new SugerenciaPagoResponse(recurrente, CandidatoPagoResponse.from(p.movimiento(), true)));
        }
        return sugerencias;
    }

    private List<TransaccionEntity> gastosSinEnlazar(YearMonth mes, UserEntity user) {
        return transaccionRepository.gastosSinPagoDeRecurrente(user.getId(),
                mes.minusMonths(RecurrentePagoEntity.MESES_MARGEN).atDay(1),
                mes.plusMonths(RecurrentePagoEntity.MESES_MARGEN).atEndOfMonth());
    }

    private static void comprobarMesLibre(GastoRecurrenteEntity gasto, YearMonth mes) {
        if (gasto.getPagos().containsKey(mes)) {
            throw new IllegalStateException(gasto.getNombre() + " ya tiene un pago enlazado ese mes");
        }
        if (gasto.getCobroEnMes(mes).isEmpty()) {
            throw new IllegalArgumentException("Ese mes no toca pagar " + gasto.getNombre());
        }
    }

    private void guardar(GastoRecurrenteEntity gasto, YearMonth mes, TransaccionEntity movimiento) {
        if (!RecurrentePagoEntity.puedePagar(movimiento, mes)) {
            throw new IllegalArgumentException(
                    "El pago tiene que ser un gasto con fecha del mismo mes, del anterior o del siguiente");
        }
        RecurrentePagoEntity pago = new RecurrentePagoEntity();
        pago.setGastoRecurrente(gasto);
        pago.setTransaccion(movimiento);
        pago.setMes(mes.atDay(1));
        try {
            repository.saveAndFlush(pago);
        } catch (DataIntegrityViolationException e) {
            // Dos peticiones a la vez (doble clic): la base de datos solo deja una.
            throw new IllegalStateException("Ese pago ya se había guardado", e);
        }
    }
}
