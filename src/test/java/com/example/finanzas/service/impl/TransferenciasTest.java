package com.example.finanzas.service.impl;

import com.example.finanzas.dto.inversion.RetiradaDTO;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.TransaccionEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TransferenciasTest extends ServiceTestBase {

    private void saldos(String enCorriente, String enAhorro, String enBroker) {
        assertThat(saldo(corriente)).isEqualByComparingTo(enCorriente);
        assertThat(saldo(ahorro)).isEqualByComparingTo(enAhorro);
        assertThat(saldo(broker)).isEqualByComparingTo(enBroker);
    }

    private TransaccionEntity contrario(TransaccionEntity apunte) {
        return apuntes.values().stream()
                .filter(t -> t != apunte && apunte.getTransferenciaId().equals(t.getTransferenciaId()))
                .findFirst().orElseThrow();
    }

    @Test
    void crearHaceDosApuntesQueSumanCero() {
        TransaccionEntity salida = cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user);
        assertThat(apuntes).hasSize(2);
        assertThat(salida.getImporte()).isEqualByComparingTo("-300");
        assertThat(salida.getCuentaContrapartida()).isSameAs(broker);
        assertThat(contrario(salida).getCuentaContrapartida()).isSameAs(corriente);
        saldos("700", "0", "800");
    }

    @Test
    void editarDesdeLaSalidaActualizaLosDosApuntes() {
        TransaccionEntity salida = cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user);
        cuentaService.updateTransaccion(1L, salida.getId(), transferencia(ahorro, "100"), user);
        assertThat(apuntes).hasSize(2);
        saldos("900", "100", "500");
    }

    @Test
    void editarDesdeLaEntradaNoInvierteElSentido() {
        TransaccionEntity entrada = contrario(
                cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user));
        cuentaService.updateTransaccion(3L, entrada.getId(), transferencia(corriente, "50"), user);
        saldos("950", "0", "550");
    }

    @Test
    void borrarQuitaLosDosApuntes() {
        TransaccionEntity entrada = contrario(
                cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user));
        cuentaService.deleteTransaccion(3L, entrada.getId(), user);
        assertThat(apuntes).isEmpty();
        saldos("1000", "0", "500");
    }

    @Test
    void convertirEnIngresoQuitaLaContrapartidaYCumpleLaRegla() {
        TransaccionEntity entrada = contrario(
                cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user));
        cuentaService.updateTransaccion(3L, entrada.getId(), movimiento(INGRESO, dividendos, "20"), user);
        assertThat(apuntes).hasSize(1);
        saldos("1000", "0", "520");

        TransaccionEntity otra = contrario(
                cuentaService.addTransaccionToCuenta(1L, transferencia(broker, "300"), user));
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.updateTransaccion(3L, otra.getId(), movimiento(INGRESO, nomina, "20"), user));
    }

    @Test
    void convertirUnIngresoEnTransferenciaCreaLosDosApuntes() {
        TransaccionEntity ingreso = existente(corriente, INGRESO, nomina, "100");
        cuentaService.updateTransaccion(1L, ingreso.getId(), transferencia(ahorro, "40"), user);
        assertThat(apuntes).hasSize(2);
        saldos("960", "40", "500");
    }

    @Test
    void noSePuedeTransferirALaMismaCuenta() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                cuentaService.addTransaccionToCuenta(1L, transferencia(corriente, "10"), user));
    }

    @Test
    void retirarVendiendoBajaLaPosicionYNoTocaElEfectivo() {
        InversionEntity posicion = new InversionEntity();
        posicion.setId(50L);
        posicion.setUser(user);
        posicion.setCuenta(broker);
        posicion.setCategoria(fondos);
        posicion.setCapitalAportado(new BigDecimal("800"));
        posicion.setCapitalTotal(new BigDecimal("1000"));
        when(inversionRepository.findById(50L)).thenReturn(Optional.of(posicion));
        InversionServiceImpl inversionService = new InversionServiceImpl(
                inversionRepository, categoriaRepository, transaccionRepository, cuentaService, historial, mock(HistorialPrecios.class), null, null);

        inversionService.retirar(3L, new RetiradaDTO(50L, 1L, new BigDecimal("250"), FECHA, null), user);

        assertThat(posicion.getCapitalTotal()).isEqualByComparingTo("750");
        assertThat(posicion.getCapitalAportado()).isEqualByComparingTo("600");
        saldos("1250", "0", "500");

        assertThatIllegalArgumentException().isThrownBy(() -> inversionService.retirar(3L,
                new RetiradaDTO(null, 1L, new BigDecimal("501"), FECHA, null), user));
    }
}
