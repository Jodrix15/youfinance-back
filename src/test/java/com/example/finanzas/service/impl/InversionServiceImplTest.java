package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.inversion.ActualizarInversionDTO;
import com.example.finanzas.dto.inversion.InversionDTO;
import com.example.finanzas.dto.inversion.OperacionInversionDTO;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @Mock private HistorialPrecios precios;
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
        InversionEntity i = new InversionEntity();
        i.setId(1L);
        i.setNombre("MSCI World");
        i.setCategoria(categoria);
        i.setCuenta(broker);
        i.setUser(user);
        i.setCapitalAportado(new BigDecimal(aportado));
        i.setCapitalTotal(new BigDecimal(total));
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
        service.add(new InversionDTO(3L, "MSCI World", new BigDecimal("200"), new BigDecimal("210"), 10L, true, null, null, null, null, null, null), user);
        TransaccionEntity t = apunte();
        igual("-200", t.getImporte());
        assertEquals(TipoMovimientoEnum.INVERSION, t.getTipoMovimiento());
        assertEquals(broker, t.getCuenta());
    }

    @Test
    void altaDesdeEfectivoSinSaldoSuficienteFalla() {
        InversionDTO dto = new InversionDTO(3L, null, new BigDecimal("500.01"), BigDecimal.TEN, 10L, true, null, null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> service.add(dto, user));
        verify(repository, never()).save(any());
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void altaDeUnaPosicionQueYaTeniasNoMueveEfectivo() {
        service.add(new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 10L, false, null, null, null, null, null, null), user);
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void noSePuedePonerEnUnaCuentaCorriente() {
        cuenta(11L, TipoCuentaEnum.CORRIENTE, "500");
        InversionDTO dto = new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 11L, false, null, null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> service.add(dto, user));
    }

    @Test
    void aportarSumaAAportadoYValor() {
        InversionEntity i = posicion("100", "150");
        service.actualizar(1L, new ActualizarInversionDTO(new BigDecimal("50"), null, true, null, null, null, null, null, null, null, null), user);
        igual("150", i.getCapitalAportado());
        igual("200", i.getCapitalTotal());
        igual("-50", apunte().getImporte());
    }

    @Test
    void laAportacionLlevaLaFechaIndicadaOLaDeHoy() {
        posicion("100", "150");
        LocalDate dia = LocalDate.of(2026, 3, 5);
        service.actualizar(1L, new ActualizarInversionDTO(BigDecimal.TEN, null, true, null, dia, null, null, null, null, null, null), user);
        assertEquals(dia, apunte().getFechaTransaccion());
        verify(historial).desplazar(user, broker, dia, BigDecimal.TEN);
        clearInvocations(transaccionRepository);
        service.actualizar(1L, new ActualizarInversionDTO(BigDecimal.TEN, null, true, null, null, null, null, null, null, null, null), user);
        assertEquals(LocalDate.now(), apunte().getFechaTransaccion());
        clearInvocations(transaccionRepository);
        service.add(new InversionDTO(3L, null, BigDecimal.TEN, BigDecimal.TEN, 10L, true, dia, null, null, null, null, null), user);
        assertEquals(dia, apunte().getFechaTransaccion());
    }

    @Test
    void elValorActualMandaSobreLaAportacion() {
        InversionEntity i = posicion("100", "150");
        service.actualizar(1L, new ActualizarInversionDTO(
                new BigDecimal("50"), new BigDecimal("180"), false, null, null, null, null, null, null, null, null), user);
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

    /** 10 unidades a 15 €. */
    private InversionEntity conCantidad(String aportado) {
        InversionEntity i = posicion(aportado, "150");
        i.setCantidad(BigDecimal.TEN);
        i.setPrecio(new BigDecimal("15"));
        i.setPrecioFecha(LocalDate.now());
        i.setCodigo("IE00EJEMPLO1");
        return i;
    }

    private static OperacionInversionDTO unidades(OperacionInversionDTO.Tipo tipo, String cantidad, String precio) {
        return new OperacionInversionDTO(tipo, new BigDecimal(cantidad), new BigDecimal(precio), null, null, null, null, null);
    }

    private static ActualizarInversionDTO valoracion(String valor, String cantidad, String precio, Boolean noCotiza) {
        return new ActualizarInversionDTO(null, valor == null ? null : new BigDecimal(valor), null, null, null, null, null,
                cantidad == null ? null : new BigDecimal(cantidad), precio == null ? null : new BigDecimal(precio), noCotiza, null);
    }

    @Test
    void completarLaCantidadCambiaElValorPeroNoLoAportado() {
        InversionEntity i = posicion("100", "150");
        i.setPrecio(new BigDecimal("14.22"));
        service.actualizar(1L, valoracion(null, "10.5", "14.22", null), user);
        igual("149.31", i.getCapitalTotal());
        igual("100", i.getCapitalAportado());
        verify(precios).apuntar(i, LocalDate.now(), new BigDecimal("14.22"));
        verify(historial).registrarHoy(user);
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void sinCompletarElValorSigueAMano() {
        InversionEntity i = posicion("100", "150");
        service.actualizar(1L, valoracion("160", null, null, null), user);
        igual("160", i.getCapitalTotal());
        assertThrows(IllegalArgumentException.class, () -> service.actualizar(1L, valoracion(null, "10", null, null), user));
        assertThrows(IllegalArgumentException.class, () -> service.actualizar(1L, valoracion(null, null, "10", null), user));
    }

    @Test
    void conCantidadElValorNoSeEscribe() {
        InversionEntity i = conCantidad("100");
        assertThrows(IllegalArgumentException.class, () -> service.actualizar(1L, valoracion("99", null, null, null), user));
        assertThrows(IllegalArgumentException.class, () -> service.actualizar(1L, new ActualizarInversionDTO(
                BigDecimal.TEN, null, true, null, null, null, null, null, null, null, null), user));
        igual("150", i.getCapitalTotal());

        // Salvo que deje de cotizar: entonces pierde la cantidad y el precio.
        service.actualizar(1L, valoracion("99", null, null, true), user);
        igual("99", i.getCapitalTotal());
        assertNull(i.getCantidad());
        assertNull(i.getPrecio());
        verify(precios).borrar(i);
    }

    @Test
    void comprarSumaUnidadesYSaleDelEfectivo() {
        InversionEntity i = conCantidad("100");
        service.operar(1L, unidades(OperacionInversionDTO.Tipo.COMPRA, "2", "16"), user);
        igual("12", i.getCantidad());
        igual("132", i.getCapitalAportado());
        igual("180", i.getCapitalTotal());
        igual("-32", apunte().getImporte());
        assertEquals("Compra de MSCI World", apunte().getDescripcion());
    }

    @Test
    void comprarSinEfectivoSuficienteNoCambiaNada() {
        InversionEntity i = conCantidad("100");
        assertThrows(IllegalArgumentException.class,
                () -> service.operar(1L, unidades(OperacionInversionDTO.Tipo.COMPRA, "50", "10.01"), user));
        igual("10", i.getCantidad());
        igual("100", i.getCapitalAportado());
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void venderBajaElAportadoEnProporcionYDejaElDineroEnLaCuenta() {
        InversionEntity i = conCantidad("100");
        service.operar(1L, unidades(OperacionInversionDTO.Tipo.VENTA, "4", "16"), user);
        igual("6", i.getCantidad());
        igual("60", i.getCapitalAportado());
        igual("90", i.getCapitalTotal());
        igual("64", apunte().getImporte());
        assertThrows(IllegalArgumentException.class,
                () -> service.operar(1L, unidades(OperacionInversionDTO.Tipo.VENTA, "6.0001", "16"), user));
    }

    @Test
    void venderlaEnteraLaBorra() {
        InversionEntity i = conCantidad("100");
        assertTrue(service.operar(1L, unidades(OperacionInversionDTO.Tipo.VENTA, "10", "16"), user).isEmpty());
        igual("160", apunte().getImporte());
        verify(repository).delete(i);
        verify(historial).registrarHoy(user);
    }

    @Test
    void sinCantidadSeAportaYSeRetiraPorImporte() {
        InversionEntity i = posicion("100", "150");
        BigDecimal treinta = new BigDecimal("30");
        service.operar(1L, new OperacionInversionDTO(OperacionInversionDTO.Tipo.COMPRA, null, null, treinta, false, null, null, null), user);
        igual("130", i.getCapitalAportado());
        igual("180", i.getCapitalTotal());
        verify(transaccionRepository, never()).save(any());
        service.operar(1L, new OperacionInversionDTO(OperacionInversionDTO.Tipo.VENTA, null, null, new BigDecimal("90"), null, null, null, null), user);
        igual("65", i.getCapitalAportado());
        igual("90", i.getCapitalTotal());
        assertThrows(IllegalArgumentException.class,
                () -> service.operar(1L, unidades(OperacionInversionDTO.Tipo.COMPRA, "1", "1"), user));
        assertThrows(IllegalArgumentException.class, () -> service.operar(1L, new OperacionInversionDTO(
                OperacionInversionDTO.Tipo.COMPRA, null, null, treinta, false, LocalDate.now().plusDays(1), null, null), user));
    }

    @Test
    void retirarDeUnaConCantidadVendeLasUnidadesJustas() {
        InversionEntity i = conCantidad("100");
        service.retirar(10L, new RetiradaDTO(1L, 20L, new BigDecimal("75"), LocalDate.now(), null), user);
        igual("5", i.getCantidad());
        igual("75", i.getCapitalTotal());
        igual("50", i.getCapitalAportado());
    }

    @Test
    void repartirConCantidadNoPierdeUnidadesNiDinero() {
        InversionEntity original = conCantidad("100");
        original.setCantidad(new BigDecimal("84.37"));
        original.setPrecio(new BigDecimal("14.22"));
        original.valorarPorPrecio();
        igual("1199.74", original.getCapitalTotal());
        cuenta(12L, TipoCuentaEnum.INVERSION, "0");
        cuenta(13L, TipoCuentaEnum.INVERSION, "0");
        when(repository.findByUserId(user.getId())).thenReturn(List.of(original));
        List<InversionEntity> partes = service.repartir(1L, new RepartirInversionDTO(List.of(
                new RepartirInversionDTO.Tramo(12L, null, new BigDecimal("100")),
                new RepartirInversionDTO.Tramo(13L, null, new BigDecimal("333.33")))), user);

        assertEquals(3, partes.size());
        igual("84.37", partes.stream().map(InversionEntity::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add));
        igual("1199.74", partes.stream().map(InversionEntity::getCapitalTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        for (InversionEntity p : partes) {
            BigDecimal guardado = p.getCapitalTotal();
            p.valorarPorPrecio();
            igual(guardado.toPlainString(), p.getCapitalTotal());
            assertEquals("IE00EJEMPLO1", p.getCodigo());
        }

        RepartirInversionDTO otroActivo = new RepartirInversionDTO(List.of(
                new RepartirInversionDTO.Tramo(12L, "Apple", new BigDecimal("50"))));
        assertThrows(IllegalArgumentException.class, () -> service.repartir(1L, otroActivo, user));
    }

    @Test
    void noSeAccedeALaPosicionDeOtro() {
        posicion("100", "150");
        UserEntity otro = UserEntity.builder().id(UUID.randomUUID()).build();
        assertThrows(AccessDeniedException.class, () -> service.getInversionById(1L, otro));
        assertThrows(AccessDeniedException.class, () -> service.remove(1L, otro));
    }
}
