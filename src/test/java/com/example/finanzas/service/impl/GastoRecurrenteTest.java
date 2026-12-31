package com.example.finanzas.service.impl;

import com.example.finanzas.dto.gasto.ActualizarGasto;
import com.example.finanzas.dto.gasto.CrearGasto;
import com.example.finanzas.model.Gastos.GastoRecurrenteEntity;
import com.example.finanzas.model.Gastos.RecurrentePeriodoEntity;
import com.example.finanzas.model.Gastos.RecurrentePrecioEntity;
import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoImporteEnum;
import com.example.finanzas.model.enums.TipoPagoEnum;
import com.example.finanzas.repository.GastoRecurrenteRepository;
import com.example.finanzas.repository.RecurrentePrecioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GastoRecurrenteTest extends ServiceTestBase {

    private final GastoRecurrenteRepository repository = mock(GastoRecurrenteRepository.class);
    private final RecurrentePrecioRepository precioRepository = mock(RecurrentePrecioRepository.class);
    private final GastoRecurrenteServiceImpl service = new GastoRecurrenteServiceImpl(
            repository, precioRepository, categoriaRepository, recurrentePagoRepository);
    private GastoRecurrenteEntity gasto;

    @BeforeEach
    void gastoMensualFijo() {
        gasto = new GastoRecurrenteEntity();
        gasto.setId(1L);
        gasto.setUser(user);
        gasto.setCategoria(comida);
        gasto.setNombre("Luz");
        gasto.setTipoPago(TipoPagoEnum.SUSCRIPCION);
        gasto.setFrecuencia(FrecuenciaEnum.MENSUAL);
        gasto.setActive(true);
        when(repository.findById(1L)).thenReturn(Optional.of(gasto));
        when(repository.findByUserId(user.getId())).thenReturn(List.of(gasto));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private RecurrentePeriodoEntity tramo(LocalDate inicio, LocalDate fin) {
        RecurrentePeriodoEntity p = new RecurrentePeriodoEntity();
        p.setId((long) gasto.getPeriodos().size() + 1);
        p.setGastoRecurrente(gasto);
        p.setFechaInicio(inicio);
        p.setFechaFin(fin);
        gasto.getPeriodos().add(p);
        return p;
    }

    private void precio(LocalDate fecha, String importe) {
        RecurrentePrecioEntity p = new RecurrentePrecioEntity();
        p.setId((long) gasto.getHistorial().size() + 1);
        p.setGastoRecurrente(gasto);
        p.setFechaVariacionImporte(fecha);
        p.setImporte(new BigDecimal(importe));
        gasto.getHistorial().add(p);
    }

    private void activar(boolean activo) {
        service.update(1L, new ActualizarGasto("Luz", 12L, TipoPagoEnum.SUSCRIPCION, FrecuenciaEnum.MENSUAL,
                LocalDate.of(2020, 1, 1), activo, null, null), user);
    }

    @Test
    void bajaYReactivacionConservanElTramoAnterior() {
        RecurrentePeriodoEntity primero = tramo(LocalDate.of(2025, 3, 10), null);

        activar(false);
        assertThat(primero.getFechaFin()).isNotNull();
        assertThat(gasto.isActive()).isFalse();
        assertThat(gasto.getFechaProximoPago()).isNull();

        activar(true);
        assertThat(gasto.getPeriodos()).hasSize(2);
        assertThat(primero.getFechaInicio()).isEqualTo(LocalDate.of(2025, 3, 10));
        assertThat(primero.getFechaFin()).isNotNull();
        assertThat(gasto.getPeriodoActual()).isPresent().get().isNotSameAs(primero);
    }

    @Test
    void fijoUsaElPrecioEnVigorElDiaDeCobro() {
        tramo(LocalDate.of(2025, 1, 10), null);
        precio(LocalDate.of(2025, 1, 10), "10");
        precio(LocalDate.of(2025, 3, 15), "12");
        assertThat(gasto.getImporteEnMes(YearMonth.of(2025, 3))).isEqualByComparingTo("10");
        assertThat(gasto.getImporteEnMes(YearMonth.of(2025, 4))).isEqualByComparingTo("12");
    }

    @Test
    void variableSinApunteCuentaCero() {
        gasto.setTipoImporte(TipoImporteEnum.VARIABLE);
        tramo(LocalDate.of(2025, 1, 10), null);
        precio(LocalDate.of(2025, 3, 20), "45");
        assertThat(gasto.getImporteEnMes(YearMonth.of(2025, 3))).isEqualByComparingTo("45");
        assertThat(gasto.getImporteEnMes(YearMonth.of(2025, 4))).isEqualByComparingTo("0");
    }

    @Test
    void anualSoloCargaEnSuMes() {
        gasto.setFrecuencia(FrecuenciaEnum.ANUAL);
        LocalDate esteMes = LocalDate.now().withDayOfMonth(1).minusYears(1);
        RecurrentePeriodoEntity tramo = tramo(esteMes, null);
        precio(esteMes, "120");
        assertThat(service.getResumen(user, TipoPagoEnum.SUSCRIPCION).gastoMensual()).isEqualByComparingTo("120");

        tramo.setFechaInicio(esteMes.minusMonths(1));
        assertThat(service.getResumen(user, TipoPagoEnum.SUSCRIPCION).gastoMensual()).isEqualByComparingTo("0");
    }

    @Test
    void altaEnDia31CobraElUltimoDiaDeLosMesesCortos() {
        RecurrentePeriodoEntity tramo = tramo(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 27));
        assertThat(tramo.getFechaUltimoPago()).isEqualTo(LocalDate.of(2026, 1, 31));
        tramo.setFechaFin(LocalDate.of(2026, 2, 28));
        assertThat(tramo.getFechaUltimoPago()).isEqualTo(LocalDate.of(2026, 2, 28));

        assertThat(tramo.proximoCobroTras(LocalDate.of(2026, 1, 30))).isEqualTo(LocalDate.of(2026, 1, 31));
        assertThat(tramo.proximoCobroTras(LocalDate.of(2026, 1, 31))).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(tramo.proximoCobroTras(LocalDate.of(2026, 2, 28))).isEqualTo(LocalDate.of(2026, 3, 31));
    }

    @Test
    void anualDeAltaEl29DeFebreroCobraEl28LosAniosNoBisiestos() {
        gasto.setFrecuencia(FrecuenciaEnum.ANUAL);
        RecurrentePeriodoEntity tramo = tramo(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28));
        assertThat(tramo.getFechaUltimoPago()).isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(tramo.proximoCobroTras(LocalDate.of(2027, 3, 1))).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void bajaAntesDelPrimerPagoNoTieneUltimoPago() {
        assertThat(tramo(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 1)).getFechaUltimoPago()).isNull();
    }

    /** Fecha con la que nace el precio de un gasto dado de alta con ese primer pago. */
    private LocalDate fechaDelPrecioInicial(LocalDate primerPago, TipoImporteEnum tipoImporte) {
        clearInvocations(precioRepository);
        service.add(new CrearGasto("Alquiler", 12L, TipoPagoEnum.RECURRENTE, FrecuenciaEnum.MENSUAL,
                primerPago, new BigDecimal("700"), tipoImporte), user);
        ArgumentCaptor<RecurrentePrecioEntity> precio = ArgumentCaptor.forClass(RecurrentePrecioEntity.class);
        verify(precioRepository).save(precio.capture());
        return precio.getValue().getFechaVariacionImporte();
    }

    @Test
    void elPrecioInicialDeUnFijoRigeDesdeElPrimerPago() {
        LocalDate antiguo = LocalDate.of(2024, 3, 1);
        LocalDate futuro = LocalDate.now().plusMonths(2);
        assertThat(fechaDelPrecioInicial(antiguo, TipoImporteEnum.FIJO)).isEqualTo(antiguo);
        assertThat(fechaDelPrecioInicial(futuro, TipoImporteEnum.FIJO)).isEqualTo(futuro);
    }

    @Test
    void elImporteInicialDeUnVariableEsElDeAhora() {
        LocalDate futuro = LocalDate.now().plusMonths(2);
        assertThat(fechaDelPrecioInicial(LocalDate.of(2024, 3, 1), TipoImporteEnum.VARIABLE))
                .isEqualTo(LocalDate.now());
        assertThat(fechaDelPrecioInicial(futuro, TipoImporteEnum.VARIABLE)).isEqualTo(futuro);
    }
}
