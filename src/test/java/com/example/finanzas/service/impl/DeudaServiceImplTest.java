package com.example.finanzas.service.impl;

import com.example.finanzas.dto.Deuda.PagoDeudaDTO;
import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.model.DeudaEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.DeudaCambioRepository;
import com.example.finanzas.repository.DeudaRepository;
import com.example.finanzas.service.CuentaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeudaServiceImplTest {

    @Mock private DeudaRepository repository;
    @Mock private CuentaService cuentaService;
    @Mock private DeudaCambioRepository cambioRepository;
    @InjectMocks private DeudaServiceImpl service;

    private final UserEntity user = UserEntity.builder().id(UUID.randomUUID()).username("ana").build();

    private DeudaEntity deuda(String importe, String interes, String pagado, String cuota, FrecuenciaEnum frecuencia) {
        DeudaEntity d = new DeudaEntity();
        d.setId(1L);
        d.setUser(user);
        d.setNombreDeuda("Coche");
        d.setAcreedor("Banco");
        d.setImporte(new BigDecimal(importe));
        d.setInteres(interes == null ? null : new BigDecimal(interes));
        d.setCantidadPagada(new BigDecimal(pagado));
        d.setCuota(new BigDecimal(cuota));
        d.setFrecuencia(frecuencia);
        return d;
    }

    private void gastoMensualEs(String esperado, DeudaEntity... deudas) {
        when(repository.findByUserId(user.getId())).thenReturn(List.of(deudas));
        BigDecimal real = service.getResumen(user).gastoMensualEstimado();
        assertEquals(0, new BigDecimal(esperado).compareTo(real), "gasto mensual: " + real);
    }

    @Test
    void gastoMensualUsaLaCuotaReal() {
        DeudaEntity d = deuda("12000", null, "0", "250", FrecuenciaEnum.MENSUAL);
        d.setFechaVencimiento(LocalDate.now().plusMonths(12));
        gastoMensualEs("250", d);
    }

    @Test
    void cuotaAnualSeReparteEntreDoce() {
        gastoMensualEs("100", deuda("12000", null, "0", "1200", FrecuenciaEnum.ANUAL));
    }

    @Test
    void sinCuotaSeEstimaConLosMesesQueFaltan() {
        DeudaEntity d = deuda("1200", null, "200", "0", FrecuenciaEnum.MENSUAL);
        d.setFechaVencimiento(LocalDate.now().withDayOfMonth(1).plusMonths(10));
        gastoMensualEs("100", d);
    }

    @Test
    void saldadasVencidasYNoIniciadasNoCuentan() {
        DeudaEntity saldada = deuda("1000", "10", "1100", "50", FrecuenciaEnum.MENSUAL);
        DeudaEntity vencida = deuda("1000", null, "0", "50", FrecuenciaEnum.MENSUAL);
        vencida.setFechaVencimiento(LocalDate.now().minusDays(1));
        DeudaEntity futura = deuda("1000", null, "0", "50", FrecuenciaEnum.MENSUAL);
        futura.setFechaInicio(LocalDate.now().plusDays(1));
        gastoMensualEs("0", saldada, vencida, futura);
    }

    @Test
    void totalesConIntereses() {
        when(repository.findByUserId(user.getId()))
                .thenReturn(List.of(deuda("1000", "10", "300", "0", FrecuenciaEnum.MENSUAL)));
        var r = service.getResumen(user);
        assertEquals(0, new BigDecimal("1100").compareTo(r.totalConIntereses()));
        assertEquals(0, new BigDecimal("800").compareTo(r.totalPendiente()));
        assertEquals(0, new BigDecimal("300").compareTo(r.totalPagado()));
    }

    @Test
    void pagarCreaElGastoYSumaALoPagado() {
        DeudaEntity d = deuda("1000", "10", "1000", "0", FrecuenciaEnum.MENSUAL);
        when(repository.findById(1L)).thenReturn(Optional.of(d));
        when(repository.save(d)).thenReturn(d);
        LocalDate fecha = LocalDate.of(2026, 5, 3);

        DeudaEntity pagada = service.pagar(1L, new PagoDeudaDTO(7L, 9L, new BigDecimal("100"), fecha), user);

        assertEquals(0, pagada.getCantidadPendiente().signum());
        ArgumentCaptor<TransaccionDTO> dto = ArgumentCaptor.forClass(TransaccionDTO.class);
        verify(cuentaService).addTransaccionToCuenta(eq(7L), dto.capture(), eq(user));
        assertEquals(TipoMovimientoEnum.GASTO, dto.getValue().tipoMovimiento());
        assertEquals(9L, dto.getValue().categoriaId());
        assertEquals(new BigDecimal("100"), dto.getValue().importe());
        assertEquals(fecha, dto.getValue().fecha());
    }

    @Test
    void noSePuedePagarMasDeLoPendiente() {
        when(repository.findById(1L))
                .thenReturn(Optional.of(deuda("1000", null, "950", "0", FrecuenciaEnum.MENSUAL)));
        PagoDeudaDTO pago = new PagoDeudaDTO(7L, 9L, new BigDecimal("50.01"), LocalDate.now());
        assertThrows(IllegalArgumentException.class, () -> service.pagar(1L, pago, user));
        verifyNoInteractions(cuentaService);
        verify(repository, never()).save(any());
    }

    @Test
    void siElGastoFallaLaDeudaNoCambia() {
        DeudaEntity d = deuda("1000", null, "0", "0", FrecuenciaEnum.MENSUAL);
        when(repository.findById(1L)).thenReturn(Optional.of(d));
        when(cuentaService.addTransaccionToCuenta(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("cuenta de inversión"));
        PagoDeudaDTO pago = new PagoDeudaDTO(7L, 9L, BigDecimal.TEN, LocalDate.now());
        assertThrows(IllegalArgumentException.class, () -> service.pagar(1L, pago, user));
        assertEquals(0, d.getCantidadPagada().signum());
        verify(repository, never()).save(any());
    }

    @Test
    void noSeAccedeALaDeudaDeOtro() {
        when(repository.findById(1L))
                .thenReturn(Optional.of(deuda("1000", null, "0", "0", FrecuenciaEnum.MENSUAL)));
        UserEntity otro = UserEntity.builder().id(UUID.randomUUID()).build();
        PagoDeudaDTO pago = new PagoDeudaDTO(7L, 9L, BigDecimal.TEN, LocalDate.now());
        assertThrows(AccessDeniedException.class, () -> service.getDeuda(1L, otro));
        assertThrows(AccessDeniedException.class, () -> service.pagar(1L, pago, otro));
        verifyNoInteractions(cuentaService);
    }
}
