package com.example.finanzas.service.impl;

import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.ImportarMovimientosDTO.Linea;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.dto.importacion.MovimientoLeidoResponse;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ImportacionTest extends ServiceTestBase {

    private ImportacionServiceImpl importacion;

    @BeforeEach
    void preparar() {
        user.setMoneda(com.example.finanzas.model.enums.MonedaEnum.EUR);
        importacion = new ImportacionServiceImpl(cuentaService, recurrentePagoRepository,
                huchaMovimientoRepository, fondosHuchas, org.mockito.Mockito.mock(TransferenciasAlImportar.class),
                org.mockito.Mockito.mock(com.example.finanzas.service.HuchaService.class));
    }

    private LecturaCsvResponse leer(String csv) {
        return importacion.leer(1L, csv.getBytes(StandardCharsets.UTF_8), user);
    }

    private static Linea linea(String importe, Long categoriaId, Long otraCuentaId) {
        return new Linea(FECHA, new BigDecimal(importe), "nota", categoriaId, otraCuentaId, null, null, null, null);
    }

    private void importar(Linea... lineas) {
        importacion.importar(1L, new ImportarMovimientosDTO(List.of(lineas)), user);
    }

    // ── Lectura ──────────────────────────────────────────────────────────────

    @Test
    void extractoEspanolConPreambuloYWindows1252() {
        String csv = """
                Titular;Prueba
                IBAN;ES00 0000

                Fecha operación;Fecha valor;Concepto;Importe (€);Saldo
                05/01/2026;06/01/2026;"PANADERÍA; ""LA ESPIGA""\";-1.234,50;100,00
                31/01/2026;31/01/2026;Nómina;+2.000,00 €;2.100,00
                """;
        LecturaCsvResponse r = importacion.leer(1L, csv.getBytes(Charset.forName("windows-1252")), user);
        assertThat(r.avisos()).isEmpty();
        assertThat(r.movimientos()).containsExactly(
                new MovimientoLeidoResponse(5, LocalDate.of(2026, 1, 5), "PANADERÍA; \"LA ESPIGA\"",
                        new BigDecimal("-1234.50"), false, false, List.of(), null),
                new MovimientoLeidoResponse(6, LocalDate.of(2026, 1, 31), "Nómina", new BigDecimal("2000.00"), false, false, List.of(), null));
    }

    @Test
    void cargoYAbonoEnColumnasSeparadas() {
        LecturaCsvResponse r = leer("Fecha;Concepto;Cargo;Abono\n01/02/2026;Luz;45,10;\n02/02/2026;Bizum;;20\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::importe)
                .containsExactly(new BigDecimal("-45.10"), new BigDecimal("20.00"));
    }

    @Test
    void colVaciaDelanteConceptoYMovimientoYDosDivisas() {
        LecturaCsvResponse r = leer("""
                ,Últimos movimientos,,,,,,,,
                ,,,,,,,,,
                ,F.Valor,Fecha,Concepto,Movimiento,Importe,Divisa,Disponible,Divisa,Observaciones
                ,01/12/2026,01/12/2026,Transferencia recibida,De ana pérez,75,EUR,120.53,EUR,
                ,13/12/2026,14/12/2026,Pago con tarjeta,Panadería,-3.2,EUR,117.33,EUR,
                """);
        assertThat(r.avisos()).isEmpty();
        assertThat(r.movimientos()).extracting(m -> m.fecha() + " " + m.importe() + " " + m.descripcion()).containsExactly(
                "2026-12-01 75.00 Transferencia recibida · De ana pérez", "2026-12-14 -3.20 Pago con tarjeta · Panadería");
    }

    @Test
    void elProductoDiceSiEsDeUnaHucha() {
        LecturaCsvResponse r = leer("""
                Tipo,Producto,Fecha de inicio,Fecha de finalización,Descripción,Importe,Comisión,Divisa,State,Saldo
                Transferir,Actual,2026-12-01 09:00:00,2026-12-01 09:00:01,To Ana Pérez,-75.00,0.00,EUR,COMPLETADO,50.00
                Transferir,Ahorros,2026-12-16 18:00:00,2026-12-16 18:00:00,Retirada del Pocket,-8.00,0.00,EUR,COMPLETADO,90.00
                """);
        assertThat(r.avisos()).isEmpty();
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::deHucha).containsExactly(false, true);
    }

    @Test
    void formatoInglesConComisionEstadoYMoneda() {
        LecturaCsvResponse r = leer("""
                Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance
                CARD,Current,2026-01-05 10:00:00,2026-01-06 10:00:00,Coffee,"-1,234.50",0.50,EUR,COMPLETED,10
                CARD,Current,2026-01-07 10:00:00,,Hotel,-90.00,0.00,EUR,REVERTED,10
                CARD,Current,2026-01-08 10:00:00,,Taxi,-9.00,0.00,USD,COMPLETED,10
                """);
        assertThat(r.movimientos()).hasSize(1);
        assertThat(r.movimientos().getFirst().importe()).isEqualByComparingTo("-1235.00");
        assertThat(r.movimientos().getFirst().fecha()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(r.avisos()).hasSize(2);
    }

    @Test
    void losInteresesSeApuntanSinLoRetenido() {
        LecturaCsvResponse r = leer("""
                "datetime","date","account_type","category","type","asset_class","name","symbol","shares","price","amount","fee","tax","currency","original_amount","original_currency","fx_rate","description","transaction_id","counterparty_name","counterparty_iban","payment_reference","mcc_code"
                "2026-03-01T08:30:00.500Z","2026-03-01","DEFAULT","CASH","INTEREST_PAYMENT","","","","","","10.000000","","-1.90","EUR","","","","Intereses de febrero","a1","","","",""
                "2026-03-02T08:30:00.500Z","2026-03-02","DEFAULT","CASH","TRANSFER_INSTANT_INBOUND","","","","","","50.000000","","","EUR","","","","Transferencia","a2","","","",""
                "2026-03-03T08:30:00.500Z","2026-03-03","DEFAULT","CASH","DIVIDEND","","","","","","20.000000","-1.00","-3.80","EUR","","","","Con comisión","a3","","","",""
                "2026-03-04T08:30:00.500Z","2026-03-04","DEFAULT","CASH","INTEREST_PAYMENT","","","","","","4.000000","","0.76","EUR","","","","Retención devuelta","a4","","","",""
                "2026-03-05T08:30:00.500Z","2026-03-05","DEFAULT","CASH","INTEREST_PAYMENT","","","","","","4.000000","","n/d","EUR","","","","Retención ilegible","a5","","","",""
                """);
        assertThat(r.movimientos()).extracting(m -> m.fecha() + " " + m.importe() + " " + m.descripcion()).containsExactly(
                "2026-03-01 8.10 Intereses de febrero", "2026-03-02 50.00 Transferencia",
                "2026-03-03 15.20 Con comisión", "2026-03-04 4.76 Retención devuelta");
        assertThat(r.avisos()).containsExactly("Línea 6: no se entiende el importe.");
    }

    @Test
    void elCsvQueExportaLaAppSePuedeLeer() {
        LecturaCsvResponse r = leer("\uFEFFFecha;Tipo;Categoría;Descripción;Importe;Otra cuenta\n"
                + "2026-01-05;Gasto;Comida;Mercado;-12,30;\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::descripcion).containsExactly("Mercado");
    }

    @Test
    void lasFechasAmericanasSeDetectanConElArchivoEntero() {
        LecturaCsvResponse r = leer("Date,Description,Amount\n01/02/2026,a,-1.00\n01/31/2026,b,-1.00\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::fecha)
                .containsExactly(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 31));
    }

    @Test
    void losMilesSinDecimalesNoSeConfunden() {
        LecturaCsvResponse r = leer("Fecha;Concepto;Importe\n01/02/2026;a;1.234\n01/02/2026;b;-5,5\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::importe)
                .containsExactly(new BigDecimal("1234.00"), new BigDecimal("-5.50"));
    }

    @Test
    void loQueNoSeEntiendeSeAvisaYNoSeInventa() {
        LecturaCsvResponse r = leer("Fecha;Concepto;Importe\n31/02/2026;a;-1,00\n01/02/2026;b;12.50\n01/02/2026;c;0,00\nTotal;;-1,00\n");
        assertThat(r.movimientos()).isEmpty();
        assertThat(r.avisos()).hasSize(4);
    }

    @Test
    void archivosQueNoSirven() {
        assertThatIllegalArgumentException().isThrownBy(() -> leer(" \n"));
        assertThatIllegalArgumentException().isThrownBy(() -> leer("PK\u0003\u0004xlsx"));
        assertThatIllegalArgumentException().isThrownBy(() -> leer("Nombre;Edad\nAna;3\n"))
                .withMessageContaining("Nombre, Edad");
    }

    @Test
    void unMovimientoGuardadoSoloMarcaUnRepetido() {
        corriente.getTransacciones().add(existente(corriente, TipoMovimientoEnum.GASTO, comida, "-2"));
        LecturaCsvResponse r = leer("Fecha;Concepto;Importe\n15/01/2026;Café;-2,00\n15/01/2026;Café;-2,00\n16/01/2026;Café;-2,00\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::posibleRepetido)
                .containsExactly(true, false, false);
    }

    @Test
    void elOtroLadoDeUnaTransferenciaSeReconoceAunqueLlegueDiasDespues() {
        TransaccionEntity salida = cuentaService.addTransaccionToCuenta(2L, transferencia(corriente, "300"), user);
        TransaccionEntity entrada = apuntes.values().stream().filter(t -> t != salida).findFirst().orElseThrow();
        corriente.getTransacciones().add(entrada);
        LecturaCsvResponse r = leer("Fecha;Concepto;Importe\n17/01/2026;Traspaso;300,00\n25/01/2026;Otro;300,00\n");
        assertThat(r.movimientos()).extracting(MovimientoLeidoResponse::posibleRepetido).containsExactly(true, false);
    }

    // ── Guardado ─────────────────────────────────────────────────────────────

    @Test
    void elSignoDecideSiEsGastoOIngreso() {
        importar(linea("-10", 12L, null), linea("50", 10L, null));
        assertThat(apuntes.values()).extracting(TransaccionEntity::getTipoMovimiento)
                .containsExactly(TipoMovimientoEnum.GASTO, TipoMovimientoEnum.INGRESO);
        assertThat(saldo(corriente)).isEqualByComparingTo("1040");
    }

    @Test
    void seGuardanTodosJuntosYNoUnoAUno() {
        importar(linea("-10", 12L, null), linea("-20", 12L, null), linea("-100", null, 2L));
        assertThat(apuntes).hasSize(4);
        verify(transaccionRepository, times(1)).insertarEnLote(any());
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    void lasTransferenciasRespetanElSentido() {
        importar(linea("-100", null, 2L));
        assertThat(saldo(corriente)).isEqualByComparingTo("900");
        assertThat(saldo(ahorro)).isEqualByComparingTo("100");
        importar(linea("30", null, 2L));
        assertThat(saldo(corriente)).isEqualByComparingTo("930");
        assertThat(saldo(ahorro)).isEqualByComparingTo("70");
    }

    @Test
    void rechazaLineasIncompletasOConCategoriaDeOtroTipo() {
        assertThatIllegalArgumentException().isThrownBy(() -> importar(linea("-1", null, null)));
        assertThatIllegalArgumentException().isThrownBy(() -> importar(linea("-1", 12L, 2L)));
        assertThatIllegalArgumentException().isThrownBy(() -> importar(linea("0", 12L, null)));
        assertThatIllegalArgumentException().isThrownBy(() -> importar(linea("-1", 10L, null)));
        assertThat(apuntes).isEmpty();
    }

    @Test
    void nadieImportaEnLaCuentaDeOtro() {
        UserEntity otro = new UserEntity();
        otro.setId(UUID.randomUUID());
        assertThatThrownBy(() -> importacion.leer(1L, "Fecha;Importe\n".getBytes(StandardCharsets.UTF_8), otro))
                .isInstanceOf(AccessDeniedException.class);
    }
}
