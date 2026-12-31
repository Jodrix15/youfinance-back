package com.example.finanzas.service.impl;

import com.example.finanzas.dto.movimiento.PartirMovimientoDTO.Parte;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static com.example.finanzas.model.enums.TipoMovimientoEnum.GASTO;
import static com.example.finanzas.model.enums.TipoMovimientoEnum.INVERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PartirMovimientoTest extends ServiceTestBase {

    private CategoriaEntity ocio;
    private TransaccionEntity compra;

    @BeforeEach
    void datos() {
        ocio = categoria(14L, "Ocio", GASTO, null);
        compra = existente(corriente, GASTO, comida, "-96");
    }

    private static Parte parte(CategoriaEntity categoria, String importe) {
        return new Parte(categoria.getId(), new BigDecimal(importe), " nota ");
    }

    @Test
    void cadaParteLlevaSuCategoriaYElSaldoNoCambia() {
        cuentaService.partirMovimiento(compra.getId(), List.of(parte(comida, "72"), parte(ocio, "24.00")), user);

        assertThat(apuntes.values()).hasSize(2).allSatisfy(t -> {
            assertThat(t.getFechaTransaccion()).isEqualTo(FECHA);
            assertThat(t.getTipoMovimiento()).isEqualTo(GASTO);
            assertThat(t.getDescripcion()).isEqualTo("nota");
        });
        assertThat(compra.getImporte()).isEqualByComparingTo("-72");
        assertThat(apuntes.values()).filteredOn(t -> t.getCategoria() == ocio)
                .singleElement().satisfies(t -> assertThat(t.getImporte()).isEqualByComparingTo("-24"));
        assertThat(saldo(corriente)).isEqualByComparingTo("904");
    }

    @Test
    void siNoSumanLoMismoNoCambiaNada() {
        assertThatIllegalArgumentException().isThrownBy(() -> cuentaService.partirMovimiento(
                compra.getId(), List.of(parte(comida, "72"), parte(ocio, "20")), user));
        assertThat(apuntes).hasSize(1);
        assertThat(compra.getImporte()).isEqualByComparingTo("-96");
    }

    @Test
    void noValenCategoriasDeOtroTipo() {
        assertThatIllegalArgumentException().isThrownBy(() -> cuentaService.partirMovimiento(
                compra.getId(), List.of(parte(comida, "72"), parte(nomina, "24")), user));
    }

    @Test
    void lasAportacionesNoSeParten() {
        TransaccionEntity aportacion = existente(broker, INVERSION, fondos, "-100");
        assertThatIllegalArgumentException().isThrownBy(() -> cuentaService.partirMovimiento(
                aportacion.getId(), List.of(parte(fondos, "50"), parte(fondos, "50")), user));
    }

    @Test
    void nadieParteLosMovimientosDeOtro() {
        UserEntity otro = new UserEntity();
        otro.setId(UUID.randomUUID());
        assertThatThrownBy(() -> cuentaService.partirMovimiento(
                compra.getId(), List.of(parte(comida, "72"), parte(ocio, "24")), otro))
                .isInstanceOf(AccessDeniedException.class);
    }
}
