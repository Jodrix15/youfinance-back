package com.example.finanzas.service.impl;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.DeudaService;

import com.example.finanzas.dto.Deuda.DeudaDTO;
import com.example.finanzas.dto.Deuda.PagoDeudaDTO;
import com.example.finanzas.dto.Deuda.ResumenDeudaResponse;
import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.model.DeudaEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.DeudaCambioRepository;
import com.example.finanzas.repository.DeudaRepository;
import com.example.finanzas.model.DeudaCambioEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoCambioDeudaEnum;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DeudaServiceImpl implements DeudaService {

    private final DeudaRepository repository;
    private final CuentaService cuentaService;
    private final DeudaCambioRepository cambioRepository;

    public DeudaEntity getDeuda(Long id, UserEntity user) {
        DeudaEntity deuda = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Deuda no encontrada con id " + id));
        verificarPropiedad(deuda, user);
        return deuda;
    }

    public List<DeudaEntity> getAllDeudas(UserEntity user) {
        return repository.findByUserId(user.getId());
    }

    public DeudaEntity crear(DeudaDTO deudaDTO, UserEntity user){
        DeudaEntity deuda = new DeudaEntity();
        aplicarDTO(deuda, deudaDTO);
        deuda.setUser(user);
        return repository.save(deuda);
    }

    public BigDecimal getImporteTotal(UserEntity user) {
        BigDecimal importe = BigDecimal.ZERO;
        List<DeudaEntity> deudas = getAllDeudas(user);
        for (DeudaEntity deuda : deudas) {
            importe = importe.add(deuda.getImporteTotal());
        }
        return importe;
    }

    public BigDecimal getPendienteTotal(UserEntity user) {
        BigDecimal pendiente = BigDecimal.ZERO;
        for (DeudaEntity deuda : getAllDeudas(user)) {
            if (deuda.isExcluida()) {
                continue;
            }
            BigDecimal p = deuda.getCantidadPendiente();
            if (p != null) {
                pendiente = pendiente.add(p);
            }
        }
        return pendiente;
    }

    public ResumenDeudaResponse getResumen(UserEntity user) {
        List<DeudaEntity> deudas = getAllDeudas(user);
        BigDecimal totalPendiente = BigDecimal.ZERO;
        BigDecimal totalPagado = BigDecimal.ZERO;
        BigDecimal totalConIntereses = BigDecimal.ZERO;
        BigDecimal gastoMensual = BigDecimal.ZERO;
        LocalDate hoy = LocalDate.now();

        for (DeudaEntity deuda : deudas) {
            BigDecimal pendiente = deuda.getCantidadPendiente();
            if (pendiente != null) {
                totalPendiente = totalPendiente.add(pendiente);
            }
            if (deuda.getCantidadPagada() != null) {
                totalPagado = totalPagado.add(deuda.getCantidadPagada());
            }
            BigDecimal total = deuda.getImporteTotal();
            if (total != null) {
                totalConIntereses = totalConIntereses.add(total);
            }
            gastoMensual = gastoMensual.add(gastoMensual(deuda, hoy));
        }

        return new ResumenDeudaResponse(
                totalPendiente, totalPagado, totalConIntereses, gastoMensual, deudas.size());
    }

    /**
     * Lo que cuesta la deuda al mes: su cuota real (la anual, entre 12). Solo si
     * no tiene cuota se estima repartiendo lo pendiente entre los meses que faltan
     * hasta el vencimiento. Las saldadas, vencidas o aún no iniciadas no cuentan.
     */
    private static BigDecimal gastoMensual(DeudaEntity deuda, LocalDate hoy) {
        BigDecimal pendiente = deuda.getCantidadPendiente();
        if (pendiente == null || pendiente.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        if (deuda.getFechaInicio() != null && deuda.getFechaInicio().isAfter(hoy)) {
            return BigDecimal.ZERO;
        }
        LocalDate vencimiento = deuda.getFechaVencimiento();
        if (vencimiento != null && vencimiento.isBefore(hoy)) {
            return BigDecimal.ZERO;
        }
        BigDecimal cuota = deuda.getCuota();
        if (cuota != null && cuota.signum() > 0) {
            return deuda.getFrecuencia() == FrecuenciaEnum.ANUAL
                    ? cuota.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP)
                    : cuota;
        }
        long meses = mesesHasta(hoy, vencimiento);
        return meses > 0
                ? pendiente.divide(BigDecimal.valueOf(meses), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
    }

    /** Meses enteros desde hoy hasta la fecha de vencimiento (0 si no hay fecha o ya pasó). */
    private static long mesesHasta(LocalDate hoy, LocalDate vencimiento) {
        if (vencimiento == null) {
            return 0;
        }
        return (vencimiento.getYear() - hoy.getYear()) * 12L
                + (vencimiento.getMonthValue() - hoy.getMonthValue());
    }

    @Transactional
    public DeudaEntity update(Long id, DeudaDTO deudaDTO, UserEntity user){
        DeudaEntity deuda = getDeuda(id, user);
        BigDecimal antes = pendiente(deuda);
        aplicarDTO(deuda, deudaDTO);
        DeudaEntity guardada = repository.save(deuda);
        BigDecimal cambio = pendiente(deuda).subtract(antes);
        if (cambio.signum() != 0) {
            apuntarCambio(deuda, TipoCambioDeudaEnum.AJUSTE, LocalDate.now(), cambio, null);
        }
        return guardada;
    }

    @Override
    @Transactional
    public DeudaEntity pagar(Long id, PagoDeudaDTO pago, UserEntity user) {
        DeudaEntity deuda = getDeuda(id, user);
        BigDecimal pendiente = deuda.getCantidadPendiente();
        if (pendiente == null || pago.importe().compareTo(pendiente) > 0) {
            throw new IllegalArgumentException(
                    "El pago no puede superar lo que queda por pagar de la deuda");
        }
        // CuentaService comprueba que la cuenta y la categoría son del usuario y
        // que la cuenta admite gastos; si algo falla, no se toca la deuda.
        TransaccionEntity gasto = cuentaService.addTransaccionToCuenta(pago.cuentaId(), new TransaccionDTO(
                TipoMovimientoEnum.GASTO, pago.categoriaId(), null, pago.importe(),
                "Pago de " + deuda.getNombreDeuda(), pago.fecha()), user);
        deuda.setCantidadPagada(deuda.getCantidadPagada().add(pago.importe()));
        DeudaEntity guardada = repository.save(deuda);
        apuntarCambio(deuda, TipoCambioDeudaEnum.PAGO, pago.fecha(), pago.importe().negate(), gasto);
        return guardada;
    }

    @Override
    public List<DeudaCambioEntity> getCambios(Long id, UserEntity user) {
        getDeuda(id, user);
        return cambioRepository.findByDeudaId(id).stream()
                .sorted(Comparator.comparing(DeudaCambioEntity::getFechaReal)
                        .thenComparing(DeudaCambioEntity::getId).reversed())
                .toList();
    }

    private void apuntarCambio(DeudaEntity deuda, TipoCambioDeudaEnum tipo, LocalDate fecha,
                               BigDecimal importe, TransaccionEntity gasto) {
        DeudaCambioEntity cambio = new DeudaCambioEntity();
        cambio.setDeuda(deuda);
        cambio.setTipo(tipo);
        cambio.setFecha(fecha);
        cambio.setImporte(importe);
        cambio.setTransaccion(gasto);
        cambioRepository.save(cambio);
    }

    private static BigDecimal pendiente(DeudaEntity deuda) {
        BigDecimal p = deuda.getCantidadPendiente();
        return p != null ? p : BigDecimal.ZERO;
    }

    public void remove(Long id, UserEntity user) {
        repository.delete(getDeuda(id, user));
    }

    private void aplicarDTO(DeudaEntity deuda, DeudaDTO deudaDTO) {
        deuda.setNombreDeuda(deudaDTO.nombreDeuda());
        deuda.setImporte(deudaDTO.importe());
        deuda.setCantidadPagada(deudaDTO.cantidadPagada());
        deuda.setAcreedor(deudaDTO.acreedor());
        deuda.setInteres(deudaDTO.interes());
        deuda.setFrecuencia(deudaDTO.frecuencia());
        deuda.setCuota(deudaDTO.cuota());
        deuda.setFechaInicio(deudaDTO.fechaInicio());
        deuda.setFechaVencimiento(deudaDTO.fechaVencimiento());
        deuda.setTipo(deudaDTO.tipo());
    }

    private void verificarPropiedad(DeudaEntity deuda, UserEntity user) {
        if (!deuda.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a esta deuda");
        }
    }
}
