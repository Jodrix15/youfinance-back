package com.example.finanzas.dto;

import com.example.finanzas.dto.Deuda.DeudaDTO;
import com.example.finanzas.model.enums.FrecuenciaEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeudaDTOTest {

    private static DeudaDTO deuda(String importe, String interes, String pagada) {
        return new DeudaDTO("Coche", new BigDecimal(importe),
                pagada == null ? null : new BigDecimal(pagada), "Banco", FrecuenciaEnum.MENSUAL,
                BigDecimal.ZERO, interes == null ? null : new BigDecimal(interes), null, null, null);
    }

    @Test
    void loPagadoPuedeLlegarAlTotalConIntereses() {
        assertTrue(deuda("1000", "10", "1100").isCantidadPagadaValida());
        assertFalse(deuda("1000", "10", "1100.01").isCantidadPagadaValida());
    }

    @Test
    void sinInteresesElTopeEsElImporte() {
        assertTrue(deuda("1000", null, "1000").isCantidadPagadaValida());
        assertFalse(deuda("1000", null, "1000.01").isCantidadPagadaValida());
    }

    @Test
    void sinCantidadPagadaCuentaCero() {
        assertEquals(BigDecimal.ZERO, deuda("1000", null, null).cantidadPagada());
    }

    @Test
    void elInicioNoPuedeSerPosteriorAlVencimiento() {
        LocalDate hoy = LocalDate.of(2026, 5, 1);
        DeudaDTO mal = new DeudaDTO("Coche", BigDecimal.TEN, null, "Banco", FrecuenciaEnum.MENSUAL,
                BigDecimal.ZERO, null, hoy, hoy.minusDays(1), null);
        assertFalse(mal.isFechasValidas());
    }
}
