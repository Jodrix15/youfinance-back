package com.example.finanzas.service.impl;

import com.example.finanzas.dto.movimiento.EditarMovimientosDTO;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.TransaccionEntity;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO;
import static com.example.finanzas.model.enums.TipoMovimientoEnum.INGRESO;
import static com.example.finanzas.model.enums.TipoMovimientoEnum.INVERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Edición y borrado desde la lista: campos sueltos, de uno en uno o varios a la vez. */
class EditarMovimientosTest extends ServiceTestBase {

    private static final LocalDate OTRO_DIA = LocalDate.of(2026, 2, 3);

    private void editar(EditarMovimientosDTO cambios) {
        cuentaService.editarMovimientos(cambios, user);
    }

    private static EditarMovimientosDTO fecha(TransaccionEntity... ts) {
        return new EditarMovimientosDTO(ids(ts), OTRO_DIA, null, null, null, null, null);
    }

    private static EditarMovimientosDTO categoria(CategoriaEntity c, TransaccionEntity... ts) {
        return new EditarMovimientosDTO(ids(ts), null, null, c.getId(), null, null, null);
    }

    private static EditarMovimientosDTO cuenta(Long id, TransaccionEntity... ts) {
        return new EditarMovimientosDTO(ids(ts), null, null, null, id, null, null);
    }

    private static EditarMovimientosDTO importe(String importe, TransaccionEntity... ts) {
        return new EditarMovimientosDTO(ids(ts), null, null, null, null, null, new BigDecimal(importe));
    }

    private static List<Long> ids(TransaccionEntity... ts) {
        return List.of(ts).stream().map(TransaccionEntity::getId).toList();
    }

    private TransaccionEntity traspaso() {
        return cuentaService.addTransaccionToCuenta(1L, transferencia(ahorro, "300"), user);
    }

    private TransaccionEntity contrario(TransaccionEntity apunte) {
        return apuntes.values().stream()
                .filter(t -> t != apunte && apunte.getTransferenciaId().equals(t.getTransferenciaId()))
                .findFirst().orElseThrow();
    }

    @Test
    void cambiarUnCampoNoTocaLosDemas() {
        TransaccionEntity gasto = cuentaService.addTransaccionToCuenta(1L, movimiento(GASTO, comida, "50"), user);
        editar(fecha(gasto));
        assertThat(gasto.getFechaTransaccion()).isEqualTo(OTRO_DIA);
        assertThat(gasto.getDescripcion()).isEqualTo("nota");
        assertThat(gasto.getCategoria()).isSameAs(comida);
        assertThat(gasto.getImporte()).isEqualByComparingTo("-50");

        editar(new EditarMovimientosDTO(ids(gasto), null, "  ", null, null, null, null));
        assertThat(gasto.getDescripcion()).isNull();
    }

    @Test
    void elImporteConservaElSigno() {
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-50");
        TransaccionEntity venta = existente(broker, INVERSION, fondos, "100");
        editar(importe("80", gasto, venta));
        assertThat(saldo(corriente)).isEqualByComparingTo("920");
        assertThat(saldo(broker)).isEqualByComparingTo("580");
    }

    @Test
    void variosGastosCambianDeCategoriaYDeCuenta() {
        CategoriaEntity ocio = categoria(14L, "Ocio", GASTO, null);
        TransaccionEntity a = existente(corriente, GASTO, comida, "-10");
        TransaccionEntity b = existente(corriente, GASTO, comida, "-20");
        editar(new EditarMovimientosDTO(ids(a, b), null, null, 14L, 2L, null, null));
        assertThat(List.of(a, b)).allMatch(t -> t.getCategoria() == ocio);
        assertThat(saldo(corriente)).isEqualByComparingTo("1000");
        assertThat(saldo(ahorro)).isEqualByComparingTo("-30");
    }

    @Test
    void laCategoriaTieneQueSerDelTipoDeTodos() {
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-10");
        TransaccionEntity ingreso = existente(corriente, INGRESO, nomina, "20");
        assertThatIllegalArgumentException().isThrownBy(() -> editar(categoria(comida, gasto, ingreso)));
        assertThat(ingreso.getCategoria()).isSameAs(nomina);
    }

    @Test
    void aUnaCuentaDeInversionSoloPasanIngresosDeSuFamilia() {
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-10");
        TransaccionEntity sueldo = existente(corriente, INGRESO, nomina, "20");
        TransaccionEntity cupon = existente(corriente, INGRESO, dividendos, "5");
        assertThatIllegalArgumentException().isThrownBy(() -> editar(cuenta(3L, gasto)));
        assertThatIllegalArgumentException().isThrownBy(() -> editar(cuenta(3L, sueldo)));
        assertThat(List.of(gasto, sueldo)).allMatch(t -> t.getCuenta() == corriente);
        editar(cuenta(3L, cupon));
        assertThat(saldo(broker)).isEqualByComparingTo("505");
    }

    @Test
    void unaAportacionNoCambiaDeCuenta() {
        TransaccionEntity aportacion = existente(broker, INVERSION, fondos, "-100");
        assertThatIllegalArgumentException().isThrownBy(() -> editar(cuenta(1L, aportacion)));
    }

    @Test
    void unaTransferenciaCambiaEnLasDosCuentas() {
        TransaccionEntity salida = traspaso();
        TransaccionEntity entrada = contrario(salida);
        editar(fecha(salida));
        assertThat(entrada.getFechaTransaccion()).isEqualTo(OTRO_DIA);

        editar(importe("100", entrada));
        assertThat(saldo(corriente)).isEqualByComparingTo("900");
        assertThat(saldo(ahorro)).isEqualByComparingTo("100");

        editar(new EditarMovimientosDTO(ids(salida), null, null, null, null, 3L, null));
        assertThat(saldo(ahorro)).isEqualByComparingTo("0");
        assertThat(saldo(broker)).isEqualByComparingTo("600");

        editar(cuenta(2L, salida));
        assertThat(saldo(corriente)).isEqualByComparingTo("1000");
        assertThat(saldo(ahorro)).isEqualByComparingTo("-100");
        assertThat(contrario(salida).getCuentaContrapartida()).isSameAs(ahorro);
        assertThat(apuntes).hasSize(2);
    }

    @Test
    void unaTransferenciaNiTieneCategoriaNiVaALaMismaCuenta() {
        TransaccionEntity salida = traspaso();
        assertThatIllegalArgumentException().isThrownBy(() -> editar(categoria(comida, salida)));
        assertThatIllegalArgumentException().isThrownBy(() -> editar(cuenta(2L, salida)));
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-10");
        assertThatIllegalArgumentException().isThrownBy(() ->
                editar(new EditarMovimientosDTO(ids(gasto), null, null, null, null, 2L, null)));
    }

    @Test
    void borrarVariosAdmiteLosDosApuntesDeUnaTransferencia() {
        TransaccionEntity salida = traspaso();
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-10");
        cuentaService.borrarMovimientos(ids(salida, contrario(salida), gasto), user);
        assertThat(apuntes).isEmpty();
    }

    @Test
    void siFaltaUnoNoSeBorraNinguno() {
        TransaccionEntity gasto = existente(corriente, GASTO, comida, "-10");
        assertThatThrownBy(() -> cuentaService.borrarMovimientos(List.of(gasto.getId(), 999L), user))
                .isInstanceOf(EntityNotFoundException.class);
        assertThat(apuntes).hasSize(1);
    }
}
