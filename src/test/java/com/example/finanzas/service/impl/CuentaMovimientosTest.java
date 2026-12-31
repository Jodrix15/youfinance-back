package com.example.finanzas.service.impl;

import com.example.finanzas.dto.categoria.CrearCategoria;
import com.example.finanzas.dto.cuenta.CuentaDTO;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.OrigenIngresoEnum;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaGrupoRepository;
import com.example.finanzas.repository.GastoRecurrenteRepository;
import com.example.finanzas.repository.PresupuestoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO;
import static com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO;
import static com.example.finanzas.model.enums.TipoMovimientoEnum.INVERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CuentaMovimientosTest extends ServiceTestBase {

    // ── Saldos ──────────────────────────────────────────────────────────────

    @Test
    void saldoEsElInicialMasLosMovimientos() {
        cuentaService.addTransaccionToCuenta(1L, movimiento(INGRESO, nomina, "200"), user);
        TransaccionEntity gasto = cuentaService.addTransaccionToCuenta(1L, movimiento(GASTO, comida, "50"), user);
        assertThat(saldo(corriente)).isEqualByComparingTo("1150");

        cuentaService.updateTransaccion(1L, gasto.getId(), movimiento(GASTO, comida, "80"), user);
        assertThat(saldo(corriente)).isEqualByComparingTo("1120");

        cuentaService.deleteTransaccion(1L, gasto.getId(), user);
        assertThat(saldo(corriente)).isEqualByComparingTo("1200");
    }

    @Test
    void editarUnaVentaNoLeCambiaElSigno() {
        TransaccionEntity venta = existente(broker, INVERSION, fondos, "100");
        cuentaService.updateTransaccion(3L, venta.getId(), movimiento(INVERSION, fondos, "100"), user);
        assertThat(saldo(broker)).isEqualByComparingTo("600");
    }

    @Test
    void editarUnaAportacionSigueRestando() {
        TransaccionEntity aportacion = existente(broker, INVERSION, fondos, "-100");
        cuentaService.updateTransaccion(3L, aportacion.getId(), movimiento(INVERSION, fondos, "100"), user);
        assertThat(saldo(broker)).isEqualByComparingTo("400");
    }

    // ── Regla de las cuentas de inversión ───────────────────────────────────

    @Test
    void cuentaDeInversionAdmiteIngresosDeLaFamiliaInversion() {
        cuentaService.addTransaccionToCuenta(3L, movimiento(INGRESO, dividendos, "20"), user);
        assertThat(saldo(broker)).isEqualByComparingTo("520");
    }

    @Test
    void cuentaDeInversionRechazaIngresosDeOtraFamilia() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.addTransaccionToCuenta(3L, movimiento(INGRESO, nomina, "20"), user));

        TransaccionEntity ingreso = existente(broker, INGRESO, dividendos, "20");
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.updateTransaccion(3L, ingreso.getId(), movimiento(INGRESO, nomina, "20"), user));
        assertThat(ingreso.getCategoria()).isSameAs(dividendos);
    }

    @Test
    void cuentaDeInversionRechazaGastosNuevos() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.addTransaccionToCuenta(3L, movimiento(GASTO, comida, "20"), user));
    }

    @Test
    void gastoAntiguoEnCuentaDeInversionSePuedeEditar() {
        TransaccionEntity gasto = existente(broker, GASTO, comida, "-20");
        cuentaService.updateTransaccion(3L, gasto.getId(), movimiento(GASTO, comida, "30"), user);
        assertThat(saldo(broker)).isEqualByComparingTo("470");
    }

    @Test
    void laCategoriaDebeSerDelTipoDelMovimiento() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.addTransaccionToCuenta(1L, movimiento(INGRESO, comida, "20"), user));
    }

    @Test
    void losMovimientosDeInversionNoSeCreanAMano() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.addTransaccionToCuenta(3L, movimiento(INVERSION, fondos, "20"), user));

        TransaccionEntity ingreso = existente(broker, INGRESO, dividendos, "20");
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.updateTransaccion(3L, ingreso.getId(), movimiento(INVERSION, fondos, "20"), user));
    }

    @Test
    void noSeCambiaElTipoDeUnaCuentaConMovimientos() {
        CuentaDTO dto = new CuentaDTO("Corriente", BigDecimal.ZERO, TipoCuentaEnum.INVERSION, null, null, null);
        existente(corriente, INGRESO, nomina, "20");
        assertThatIllegalStateException().isThrownBy(() -> cuentaService.updateCuenta(1L, dto, user));
        assertThat(corriente.getTipo()).isEqualTo(TipoCuentaEnum.CORRIENTE);
    }

    @Test
    void laFamiliaInversionSoloSeBloqueaSiHayIngresosEnCuentasDeInversion() {
        CategoriaServiceImpl categoriaService = new CategoriaServiceImpl(categoriaRepository, mock(CategoriaGrupoRepository.class),
                transaccionRepository, inversionRepository, mock(GastoRecurrenteRepository.class),
                mock(PresupuestoRepository.class));
        CrearCategoria aActivo = new CrearCategoria("Dividendos", INGRESO, OrigenIngresoEnum.ACTIVO, "#2f81f7", null, null);

        when(transaccionRepository.existsByCategoriaIdAndTipoMovimientoAndCuentaTipo(
                11L, TipoMovimientoEnum.INGRESO, TipoCuentaEnum.INVERSION)).thenReturn(true);
        assertThatIllegalStateException().isThrownBy(() -> categoriaService.actualizar(11L, aActivo, user));
        assertThat(dividendos.getOrigenIngreso()).isEqualTo(OrigenIngresoEnum.INVERSION);

        when(transaccionRepository.existsByCategoriaIdAndTipoMovimientoAndCuentaTipo(
                11L, TipoMovimientoEnum.INGRESO, TipoCuentaEnum.INVERSION)).thenReturn(false);
        categoriaService.actualizar(11L, aActivo, user);
        assertThat(dividendos.getOrigenIngreso()).isEqualTo(OrigenIngresoEnum.ACTIVO);
    }
}
