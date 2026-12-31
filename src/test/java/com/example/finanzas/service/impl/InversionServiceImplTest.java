package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.inversion.ActualizarInversionDTO;
import com.example.finanzas.dto.inversion.InversionDTO;
import com.example.finanzas.dto.inversion.RepartirInversionDTO;
import com.example.finanzas.dto.inversion.RetiradaDTO;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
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
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InversionServiceImplTest {

    @Mock private InversionRepository repository;
    @Mock private CategoriaRepository categoriaRepository;
    @Mock private TransaccionRepository transaccionRepository;
    @Mock private CuentaService cuentaService;
    @Mock private HistorialInversiones historial;
    @InjectMocks private InversionServiceImpl service;

    private final UserEntity user = UserEntity.builder().id(UUID.randomUUID()).build();
    private CategoriaEntity categoria;
    private CuentaEntity broker;

    @BeforeEach
    void preparar() {
        categoria = new CategoriaEntity();
        categoria.setId(3L);
        categoria.setUser(user);
        categoria.setNombreCategoria("Acciones");
        categoria.setTipo(TipoMovimientoEnum.INVERSION);
        broker = cuenta(10L, TipoCuentaEnum.INVERSION, "500");
        when(categoriaRepository.findById(3L)).thenReturn(Optional.of(categoria));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private CuentaEntity cuenta(Long id, TipoCuentaEnum tipo, String saldo) {
        CuentaEntity c = new CuentaEntity();
        c.setId(id);
        c.setUser(user);
        c.setNombreCuenta("Cuenta " + id);
        c.setTipo(tipo);
        c.setSaldoInicial(new BigDecimal(saldo));
        c.hidratarSaldo(BigDecimal.ZERO);
        when(cuentaService.getCuenta(id, user)).thenReturn(c);
        return c;
    }

    private InversionEntity posicion(String aportado, String total) {
        InversionEntity i = new InversionEntity(1L, "MSCI World", categoria, broker, user,
                new BigDecimal(aportado), new BigDecimal(total));
        when(repository.findById(1L)).thenReturn(Optional.of(i));
        return i;
    }

    private static void igual(String esperado, BigDecimal real) {
        assertEquals(0, new BigDecimal(esperado).compareTo(real), "real: " + real);
    }

    private TransaccionEntity apunte() {
        ArgumentCaptor<TransaccionEntity> c = ArgumentCaptor.forClass(TransaccionEntity.class);
        verify(transaccionRepository).save(c.capture());
        return c.getValue();
    }

    @Test
    void altaDesdeEfectivoDescuentaDeLaCuenta() {
        service.add(new InversionDTO(3L, "MSCI World", new BigDecimal("200"), new BigDecimal("210"), 10L, true, null), user);
        TransaccionEntity t = apunte();
        igual("-200", t.getImporte());
        assertEquals(TipoMovimientoEnum.INVERSION, t.getTipoMovimiento());
        assertEquals(broker, t.getCuenta());
    }

    @Test
    void altaDesdeEfectivoSinSaldoSuficienteFalla() {
        InversionDTO dto = new InversionDTO(3L, null, new BigDecimal("500.01"), BigDecimal.TEN, 10L, true, null);
        assertThrows(IllegalArgumentException.class, () -> service.add(dto, user));
        verify(repository, never()).save(any());
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void altaDeUnaPosicionQueYaTeniasNoMueveEfectivo() {
        service.add(new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 10L, false, null), user);
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void noSePuedePonerEnUnaCuentaCorriente() {
        cuenta(11L, TipoCuentaEnum.CORRIENTE, "500");
        InversionDTO dto = new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 11L, false, null);
        assertThrows(IllegalArgumentException.class, () -> service.add(dto, user));
    }

    @Test
    void aportarSumaAAportadoYValor() {
        InversionEntity i = posicion("100", "150");
        service.actualizar(1L, new ActualizarInversionDTO(new BigDecimal("50"), null, true, null, null), user);
        igual("150", i.getCapitalAportado());
        igual("200", i.getCapitalTotal());
        igual("-50", apunte().getImporte());
    }

    @Test
    void laAportacionLlevaLaFechaIndicadaOLaDeHoy() {
        posicion("100", "150");
        LocalDate dia = LocalDate.of(2026, 3, 5);
        service.actualizar(1L, new ActualizarInversionDTO(BigDecimal.TEN, null, true, null, dia), user);
        assertEquals(dia, apunte().getFechaTransaccion());
        verify(historial).desplazar(user, broker, dia, BigDecimal.TEN);
        clearInvocations(transaccionRepository);
        service.actualizar(1L, new ActualizarInversionDTO(BigDecimal.TEN, null, true, null, null), user);
        assertEquals(LocalDate.now(), apunte().getFechaTransaccion());
        clearInvocations(transaccionRepository);
        service.add(new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 10L, true, dia), user);
        assertEquals(dia, apunte().getFechaTransaccion());
    }

    @Test
    void elValorActualMandaSobreLaAportacion() {
        InversionEntity i = posicion("100", "150");
        service.actualizar(1L, new ActualizarInversionDTO(
                new BigDecimal("50"), new BigDecimal("180"), false, null, null), user);
        igual("150", i.getCapitalAportado());
        igual("180", i.getCapitalTotal());
        igual("30", i.getPlusvalia());
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void retirarDeUnaPosicionConservaLaRentabilidad() {
        InversionEntity i = posicion("100", "150");
        BigDecimal antes = i.getPorcentajePlusvalia();
        service.retirar(10L, new RetiradaDTO(1L, 20L, new BigDecimal("75"), LocalDate.now(), null), user);

        igual("50", i.getCapitalAportado());
        igual("75", i.getCapitalTotal());
        assertEquals(0, antes.compareTo(i.getPorcentajePlusvalia()));
        igual("75", apunte().getImporte());

        ArgumentCaptor<TransaccionDTO> dto = ArgumentCaptor.forClass(TransaccionDTO.class);
        verify(cuentaService).addTransaccionToCuenta(eq(10L), dto.capture(), eq(user));
        assertEquals(TipoMovimientoEnum.TRANSFERENCIA, dto.getValue().tipoMovimiento());
        assertEquals(20L, dto.getValue().cuentaDestinoId());
        igual("75", dto.getValue().importe());
    }

    @Test
    void noSeRetiraMasDeLoQueHay() {
        posicion("100", "150");
        RetiradaDTO dePosicion = new RetiradaDTO(1L, 20L, new BigDecimal("150.01"), LocalDate.now(), null);
        RetiradaDTO deEfectivo = new RetiradaDTO(null, 20L, new BigDecimal("500.01"), LocalDate.now(), null);
        assertThrows(IllegalArgumentException.class, () -> service.retirar(10L, dePosicion, user));
        assertThrows(IllegalArgumentException.class, () -> service.retirar(10L, deEfectivo, user));
        verify(cuentaService, never()).addTransaccionToCuenta(any(), any(), any());
    }

    @Test
    void repartirNoCreaNiPierdeDinero() {
        InversionEntity original = posicion("100", "150");
        cuenta(12L, TipoCuentaEnum.INVERSION, "0");
        when(repository.findByUserId(user.getId())).thenReturn(List.of(original));

        List<InversionEntity> partes = service.repartir(1L, new RepartirInversionDTO(List.of(
                new RepartirInversionDTO.Tramo(12L, "Apple", new BigDecimal("50")))), user);

        assertEquals(2, partes.size());
        igual("150", partes.stream().map(InversionEntity::getCapitalTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        igual("100", partes.stream().map(InversionEntity::getCapitalAportado).reduce(BigDecimal.ZERO, BigDecimal::add));
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void noSePuedeRepartirMasDelValor() {
        posicion("100", "150");
        RepartirInversionDTO dto = new RepartirInversionDTO(List.of(
                new RepartirInversionDTO.Tramo(10L, "Apple", new BigDecimal("150.01"))));
        assertThrows(IllegalArgumentException.class, () -> service.repartir(1L, dto, user));
    }

    @Test
    void noSeAccedeALaPosicionDeOtro() {
        posicion("100", "150");
        UserEntity otro = UserEntity.builder().id(UUID.randomUUID()).build();
        assertThrows(AccessDeniedException.class, () -> service.getInversionById(1L, otro));
        assertThrows(AccessDeniedException.class, () -> service.remove(1L, otro));
    }
}
