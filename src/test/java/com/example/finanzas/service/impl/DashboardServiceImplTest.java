package com.example.finanzas.service.impl;

import com.example.finanzas.model.DeudaEntity;
import com.example.finanzas.model.Gastos.GastoRecurrenteEntity;
import com.example.finanzas.model.Gastos.RecurrentePeriodoEntity;
import com.example.finanzas.model.Gastos.RecurrentePrecioEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoImporteEnum;
import com.example.finanzas.model.enums.TipoPagoEnum;
import com.example.finanzas.repository.PatrimonioSnapshotRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.DeudaService;
import com.example.finanzas.service.GastoRecurrenteService;
import com.example.finanzas.service.InversionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock private CuentaService cuentaService;
    @Mock private InversionService inversionService;
    @Mock private DeudaService deudaService;
    @Mock private GastoRecurrenteService gastoRecurrenteService;
    @Mock private TransaccionRepository transaccionRepository;
    @Mock private PatrimonioSnapshotRepository snapshotRepository;
    @InjectMocks private DashboardServiceImpl service;

    private final UserEntity user = UserEntity.builder().id(UUID.randomUUID()).build();

    private static GastoRecurrenteEntity gasto(FrecuenciaEnum frecuencia) {
        GastoRecurrenteEntity g = new GastoRecurrenteEntity();
        g.setTipoPago(TipoPagoEnum.SUSCRIPCION);
        g.setFrecuencia(frecuencia);
        g.setActive(true);
        return g;
    }

    private static void tramo(GastoRecurrenteEntity g, String alta, String baja) {
        RecurrentePeriodoEntity p = new RecurrentePeriodoEntity();
        p.setId((long) g.getPeriodos().size() + 1);
        p.setGastoRecurrente(g);
        p.setFechaInicio(LocalDate.parse(alta));
        p.setFechaFin(baja == null ? null : LocalDate.parse(baja));
        g.getPeriodos().add(p);
        g.setActive(baja == null);
    }

    private static void precio(GastoRecurrenteEntity g, String fecha, String importe) {
        g.getHistorial().add(new RecurrentePrecioEntity(
                (long) g.getHistorial().size() + 1, g, LocalDate.parse(fecha), new BigDecimal(importe)));
    }

    private static void cobra(GastoRecurrenteEntity g, String mes, String esperado) {
        BigDecimal real = g.getImporteCobradoEnMes(YearMonth.parse(mes));
        assertEquals(0, new BigDecimal(esperado).compareTo(real), mes + ": " + real);
    }

    @Test
    void unGastoCanceladoSigueContandoEnLosMesesQueSePago() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-10", "2025-03-05");
        precio(g, "2025-01-10", "10");
        cobra(g, "2024-12", "0");
        cobra(g, "2025-01", "10");
        cobra(g, "2025-02", "10");
        cobra(g, "2025-03", "0"); // baja el 5, el cobro era el 10
    }

    @Test
    void losMesesDeBajaNoCuentanAunqueSeReactive() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-10", "2025-02-20");
        tramo(g, "2025-05-03", null);
        precio(g, "2025-01-10", "10");
        precio(g, "2025-05-03", "12");
        cobra(g, "2025-02", "10");
        cobra(g, "2025-03", "0");
        cobra(g, "2025-04", "0");
        cobra(g, "2025-05", "12");
    }

    @Test
    void bajaYAltaEnElMismoMesEsUnSoloCobro() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-10", "2025-03-15");
        tramo(g, "2025-03-20", null);
        precio(g, "2025-01-10", "10");
        cobra(g, "2025-03", "10");
        cobra(g, "2025-04", "10");
    }

    @Test
    void elPrecioEsElDelDiaDeCobro() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-10", null);
        precio(g, "2025-01-10", "10");
        precio(g, "2025-02-11", "15");
        cobra(g, "2025-02", "10");
        cobra(g, "2025-03", "15");
    }

    @Test
    void altaElDia31SeCobraElUltimoDiaDeLosMesesCortos() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-31", "2025-02-28");
        precio(g, "2025-01-31", "10");
        cobra(g, "2025-02", "10");
    }

    @Test
    void anualSoloEnSuMes() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.ANUAL);
        tramo(g, "2024-06-15", "2025-07-01");
        precio(g, "2024-06-15", "120");
        cobra(g, "2024-06", "120");
        cobra(g, "2025-05", "0");
        cobra(g, "2025-06", "120");
        cobra(g, "2026-06", "0");
    }

    @Test
    void variableSoloCuentaLoApuntadoEseMes() {
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        g.setTipoImporte(TipoImporteEnum.VARIABLE);
        tramo(g, "2025-01-10", "2025-03-05");
        precio(g, "2025-01-10", "40");
        precio(g, "2025-03-01", "55");
        cobra(g, "2025-01", "40");
        cobra(g, "2025-02", "0");
        cobra(g, "2025-03", "55");
        cobra(g, "2025-04", "0");
    }

    @Test
    void elResumenCuadraYUsaElMesQueViene() {
        YearMonth proximo = YearMonth.now().plusMonths(1);
        GastoRecurrenteEntity g = gasto(FrecuenciaEnum.MENSUAL);
        tramo(g, "2025-01-10", null);
        precio(g, "2025-01-10", "10");
        DeudaEntity viva = deuda("1000", "0");
        DeudaEntity saldada = deuda("1000", "1000");

        when(cuentaService.getImporteTotal(user)).thenReturn(new BigDecimal("500"));
        when(inversionService.getImporteEnPatrimonio(user)).thenReturn(new BigDecimal("300"));
        when(deudaService.getPendienteTotal(user)).thenReturn(new BigDecimal("1000"));
        when(deudaService.getAllDeudas(user)).thenReturn(List.of(viva, saldada));
        when(gastoRecurrenteService.getAllGastosRecurrentes(user)).thenReturn(List.of(g));

        var r = service.getResumen(user);
        assertEquals(new BigDecimal("-200"), r.patrimonioNeto());
        assertEquals(new BigDecimal("500"), r.capitalCuentas());
        assertEquals(new BigDecimal("300"), r.capitalInversion());
        assertEquals(new BigDecimal("1000"), r.capitalDeuda());
        // 10 de la suscripción + 50 de la deuda viva; la saldada ya no genera cuota.
        assertEquals(0, new BigDecimal("60").compareTo(r.gastoFijoProximoMes()));
        assertEquals(0, r.gastoFijoProximoMes().compareTo(
                service.getGastosFijosMes(user, proximo.getYear(), proximo.getMonthValue()).total()));
    }

    private static DeudaEntity deuda(String importe, String pagado) {
        DeudaEntity d = new DeudaEntity();
        d.setImporte(new BigDecimal(importe));
        d.setCantidadPagada(new BigDecimal(pagado));
        d.setCuota(new BigDecimal("50"));
        d.setFrecuencia(FrecuenciaEnum.MENSUAL);
        return d;
    }
}
