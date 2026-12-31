package com.example.finanzas.service.impl;

import com.example.finanzas.dto.hucha.HuchaResponse;
import com.example.finanzas.dto.hucha.HuchaResponse.EstadoHucha;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.HuchaEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoHuchaTest {

    private static final YearMonth HOY = YearMonth.of(2026, 12);

    private static HuchaResponse hucha(String meta, String fecha, String mes, boolean baja, String guardado, String gastado) {
        HuchaEntity h = new HuchaEntity();
        h.setCuenta(new CuentaEntity());
        h.setMeta(meta == null ? null : new BigDecimal(meta));
        h.setFechaMeta(fecha == null ? null : LocalDate.parse(fecha + "-01"));
        h.setAportacionMes(mes == null ? null : new BigDecimal(mes));
        h.setBajaAlGastar(baja);
        return HuchaServiceImpl.respuesta(h, new BigDecimal(guardado), new BigDecimal(gastado), HOY);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "1000, 2027-06, 400, ADELANTADA, 3, 166.67",
            "1000, 2027-06, 180, EN_PLAZO, -, 166.67",
            "1000, 2027-06, 100, EN_RIESGO, 4, 166.67",
            "1000, 2026-12, 100, FUERA_DE_PLAZO, -, -",
            "1000, 2026-01, 100, FUERA_DE_PLAZO, -, -",
            "1000, 2027-06, -, -, -, 166.67",
            "1000, -, 100, -, -, -",
            "-, -, 100, -, -, -"})
    void comparaLoPrevistoConLoQueHaceFalta(String meta, String fecha, String mes, EstadoHucha estado,
                                            Integer diferencia, BigDecimal haceFalta) {
        HuchaResponse r = hucha(meta, fecha, mes, false, "0", "0");
        assertThat(r.estado()).isEqualTo(estado);
        assertThat(r.mesesDeDiferencia()).isEqualTo(diferencia);
        assertThat(r.haceFaltaMes()).isEqualTo(haceFalta);
    }

    @Test
    void gastarSoloBajaElAvanceDeLasQueSeRellenan() {
        HuchaResponse viaje = hucha("1000", null, null, false, "1000", "400");
        assertThat(viaje.estado()).isEqualTo(EstadoHucha.CONSEGUIDA);
        assertThat(viaje.disponible()).isEqualByComparingTo("600");
        HuchaResponse emergencia = hucha("1000", null, null, true, "1000", "400");
        assertThat(emergencia.falta()).isEqualByComparingTo("400");
        assertThat(emergencia.estado()).isNull();
    }
}
