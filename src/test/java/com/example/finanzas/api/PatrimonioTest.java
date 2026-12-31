package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Sección Cuentas: el patrimonio de hoy y el pasado, y lo que se puede cambiar en ella. */
class PatrimonioTest extends ApiTestBase {

    private static final LocalDate HOY = LocalDate.now();

    @Autowired
    private JdbcTemplate sql;

    private Sesion ana;
    private long corriente, ahorro, broker, comida, fondos;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        corriente = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Corriente\",\"saldoInicial\":1000}");
        ahorro = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Ahorro\",\"saldoInicial\":50}");
        broker = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":200,\"tipo\":\"INVERSION\"}");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        fondos = crear(ana, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        gasto(corriente, "100", HOY.minusDays(20));
        gasto(corriente, "50", HOY.minusDays(5));
    }

    // ── Pasado ───────────────────────────────────────────────────────────────

    @Test
    void elSaldoPasadoSaleDeLosMovimientos() throws Exception {
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.cuentas", HOY)).isEqualByComparingTo("1100");
        assertThat(valor(r, "$.cuentas", HOY.minusDays(5))).isEqualByComparingTo("1100");
        assertThat(valor(r, "$.cuentas", HOY.minusDays(6))).isEqualByComparingTo("1150");
        assertThat(r.<List<?>>dato("$.fechas")).first().isEqualTo(HOY.minusDays(20).toString());
        assertThat(cifra("/api/patrimonio", "$.neto")).isEqualByComparingTo("1100");
    }

    @Test
    void unaInversionDeAntesDelHistorialFaltaYNoSeCuentaComoCero() throws Exception {
        posicion(broker, 300);
        comoSiVinieraDeAntes("inversion_valor", "primera");
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.total", HOY)).isEqualByComparingTo("1400");
        assertThat(valor(r, "$.total", HOY.minusDays(1))).isNull();
        assertThat(valor(r, "$.inversiones", HOY.minusDays(1))).isNull();
        assertThat(valor(r, "$.cuentas", HOY.minusDays(1))).isEqualByComparingTo("1100");
        assertThat(r.<String>dato("$.completoDesde")).isEqualTo(HOY.toString());
        assertThat(r.<List<String>>dato("$.faltan")).containsExactly("Broker");
    }

    @Test
    void unaInversionNuevaNoFaltaEnElPasado() throws Exception {
        posicion(broker, 300);
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.total", HOY.minusDays(1))).isEqualByComparingTo("1100");
        assertThat(r.<List<String>>dato("$.faltan")).isEmpty();
    }

    @Test
    void corregirUnMesRellenaElPasadoYSeQuita() throws Exception {
        posicion(broker, 300);
        comoSiVinieraDeAntes("inversion_valor", "primera");
        YearMonth mes = YearMonth.now().minusMonths(2);
        String ruta = "/api/patrimonio/elementos/c-" + broker + "/valores";
        Respuesta r = enviar(ana, HttpMethod.PUT, ruta, "{\"meses\":[{\"mes\":\"%s\",\"valor\":250.5}]}".formatted(mes));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(r.<Object>dato("$[11].valor").toString()).startsWith("250.5");
        assertThat(r.<Boolean>dato("$[10].heredado")).isFalse();
        assertThat(r.<Boolean>dato("$[11].heredado")).isTrue();
        assertThat(r.<Object>dato("$[9].valor")).isNull();
        Respuesta e = evolucion("TODO");
        assertThat(valor(e, "$.inversiones", HOY.minusDays(1))).isEqualByComparingTo("250.5");
        assertThat(e.<String>dato("$.completoDesde")).isEqualTo(mes.atEndOfMonth().toString());

        enviar(ana, HttpMethod.PUT, ruta, "{\"meses\":[{\"mes\":\"%s\",\"valor\":null}]}".formatted(mes));
        assertThat(valor(evolucion("M1"), "$.inversiones", HOY.minusDays(1))).isNull();
        assertThat(enviar(ana, HttpMethod.PUT, ruta,
                "{\"meses\":[{\"mes\":\"%s\",\"valor\":1}]}".formatted(YearMonth.now())).estado()).isEqualTo(400);
    }

    @Test
    void lasFotosAntiguasCubrenLoQueNoSeGuardaba() throws Exception {
        posicion(broker, 300);
        comoSiVinieraDeAntes("inversion_valor", "primera");
        sql.update("""
                insert into patrimonio_snapshot (user_id, mes, total_cuentas, total_inversiones, total_deudas, patrimonio_neto, actualizado_en)
                select id, ?, 1, 270, 0, 271, ? from users where username = ?""",
                HOY.minusDays(10).withDayOfMonth(1), HOY.minusDays(10).atStartOfDay(), ana.usuario());
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.inversiones", HOY.minusDays(9))).isEqualByComparingTo("270");
        assertThat(valor(r, "$.total", HOY.minusDays(9))).isEqualByComparingTo("1420");
        assertThat(valor(r, "$.total", HOY.minusDays(11))).isNull();
        // Mirando solo una cuenta, el total de la foto no sirve.
        long otro = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Otro\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
        Respuesta soloUna = get(ana, "/api/patrimonio/evolucion?rango=M1&solo=c-" + broker);
        assertThat(valor(soloUna, "$.inversiones", HOY.minusDays(9))).isNull();
        assertThat(otro).isPositive();
    }

    @Test
    void unPagoAtrasadoBajaLaDeudaDesdeSuFecha() throws Exception {
        long deuda = deuda();
        // Como si se hubiera apuntado hace diez días.
        sql.update("update deuda set historial_desde = ? where id = ?", HOY.minusDays(10), deuda);
        Respuesta pago = enviar(ana, HttpMethod.POST, "/api/deuda/" + deuda + "/pago",
                "{\"cuentaId\":%d,\"categoriaId\":%d,\"importe\":40,\"fecha\":\"%s\"}"
                        .formatted(corriente, comida, HOY.minusDays(3)));
        assertThat(pago.estado()).as(pago.cuerpo()).isEqualTo(200);
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.deudas", HOY)).isEqualByComparingTo("560");
        assertThat(valor(r, "$.deudas", HOY.minusDays(3))).isEqualByComparingTo("560");
        assertThat(valor(r, "$.deudas", HOY.minusDays(4))).isEqualByComparingTo("600");
        // Pagar una deuda no cambia el patrimonio ese día.
        assertThat(valor(r, "$.total", HOY.minusDays(3))).isEqualByComparingTo(valor(r, "$.total", HOY.minusDays(4)));
        Respuesta cambios = get(ana, "/api/deuda/" + deuda + "/cambios");
        assertThat(cambios.<List<?>>dato("$")).hasSize(1);
        assertThat(cambios.cuerpo()).contains(HOY.minusDays(3).toString());

        comoSiVinieraDeAntes("deuda", "historial_incompleto");
        assertThat(valor(evolucion("M1"), "$.total", HOY.minusDays(12))).isNull();
    }

    /** Mover dinero entre el efectivo y una posición no cambia lo que se tiene, sea hoy o con fecha pasada. */
    @Test
    void unaVentaConFechaPasadaNoCuentaElDineroDosVeces() throws Exception {
        long posicion = posicion(broker, 300);
        sql.update("update inversion_valor set fecha = ? where cuenta_id = ?", HOY.minusDays(10), broker);
        Respuesta venta = enviar(ana, HttpMethod.POST, "/api/inversion/cuentas/" + broker + "/retirada",
                "{\"inversionId\":%d,\"cuentaDestinoId\":%d,\"importe\":100,\"fecha\":\"%s\"}"
                        .formatted(posicion, ahorro, HOY.minusDays(3)));
        assertThat(venta.estado()).as(venta.cuerpo()).isLessThan(300);
        Respuesta r = evolucion("M1");
        assertThat(valor(r, "$.inversiones", HOY.minusDays(4))).isEqualByComparingTo("300");
        assertThat(valor(r, "$.inversiones", HOY.minusDays(3))).isEqualByComparingTo("200");
        for (int dias = 4; dias >= 0; dias--) {
            assertThat(valor(r, "$.total", HOY.minusDays(dias))).as("hace " + dias).isEqualByComparingTo("1400");
        }
    }

    @Test
    void cambiarLaFechaDeUnaAportacionMueveTambienElValor() throws Exception {
        crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":120,"capitalTotal":120,"cuentaId":%d,
                 "desdeEfectivo":true}""".formatted(fondos, broker));
        int apunte = get(ana, "/api/transacciones?tipo=INVERSION").dato("$.contenido[0].id");
        assertThat(enviar(ana, HttpMethod.PATCH, "/api/transacciones",
                "{\"ids\":[%d],\"fecha\":\"%s\"}".formatted(apunte, HOY.minusDays(3))).estado()).isEqualTo(204);
        Respuesta r = evolucion("M1");
        for (int dias = 4; dias >= 0; dias--) {
            assertThat(valor(r, "$.total", HOY.minusDays(dias))).as("hace " + dias).isEqualByComparingTo("1100");
        }
        assertThat(valor(r, "$.inversiones", HOY.minusDays(3))).isEqualByComparingTo("120");
    }

    @Test
    void porMesesYTrimestresAcabaHoyYSoloDesdeQueHayDatos() throws Exception {
        gasto(corriente, "1", HOY.minusYears(3));
        Respuesta meses = get(ana, "/api/patrimonio/evolucion?paso=MES");
        assertThat(meses.<List<?>>dato("$.fechas")).hasSize(12).last().isEqualTo(HOY.toString());
        assertThat(meses.<String>dato("$.fechas[10]")).isEqualTo(YearMonth.now().minusMonths(1).atEndOfMonth().toString());
        Respuesta trimestres = get(ana, "/api/patrimonio/evolucion?paso=TRIMESTRE");
        assertThat(trimestres.<List<?>>dato("$.fechas")).hasSize(8).last().isEqualTo(HOY.toString());
        // Tres años: una fecha por semana, sin pasarse de tamaño.
        assertThat(evolucion("TODO").<List<?>>dato("$.fechas")).hasSizeBetween(150, 165);
    }

    // ── Cambios ──────────────────────────────────────────────────────────────

    @Test
    void loExcluidoNoSumaEnNingunSitioYLoOcultoSi() throws Exception {
        posicion(broker, 300);
        cambiar("c-" + ahorro, "{\"oculta\":true}", 204);
        assertThat(cifra("/api/patrimonio", "$.neto")).isEqualByComparingTo("1400");
        cambiar("c-" + broker, "{\"excluida\":true}", 204);
        assertThat(cifra("/api/patrimonio", "$.neto")).isEqualByComparingTo("900");
        assertThat(cifra("/api/dashboard/resumen", "$.patrimonioNeto")).isEqualByComparingTo("900");
        assertThat(valor(evolucion("M1"), "$.total", HOY)).isEqualByComparingTo("900");
        // Eligiéndola a propósito sí se ve.
        assertThat(valor(get(ana, "/api/patrimonio/evolucion?solo=c-" + broker), "$.total", HOY))
                .isEqualByComparingTo("500");
        assertThat(get(ana, "/api/patrimonio").<List<?>>dato("$.elementos")).hasSize(3);
    }

    @Test
    void corregirElSaldoCambiaElDePartida() throws Exception {
        cambiar("c-" + corriente, "{\"nombre\":\" Nómina \",\"saldoActual\":900}", 204);
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldo")).isEqualByComparingTo("900");
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldoInicial")).isEqualByComparingTo("1050");
        assertThat(get(ana, "/api/cuenta/" + corriente).<String>dato("$.nombreCuenta")).isEqualTo("Nómina");
        cambiar("c-" + corriente, "{\"nombre\":\"  \"}", 400);
        cambiar("c-" + broker, "{\"saldoActual\":1}", 400);
        cambiar("i-0", "{\"oculta\":true}", 404);
        cambiar("c-x", "{\"oculta\":true}", 404);
    }

    @Test
    void losGruposSonDeCuentasODeDeudasYAlBorrarlosVuelvenAlSuyo() throws Exception {
        long grupo = crear(ana, "/api/patrimonio/grupos", "{\"nombre\":\"Viaje\",\"deDeudas\":false}");
        long deuda = deuda();
        cambiar("d-" + deuda, "{\"grupoId\":%d}".formatted(grupo), 400);
        cambiar("c-" + ahorro, "{\"grupoId\":%d}".formatted(grupo), 204);
        String suGrupo = "$.elementos[?(@.clave == 'c-" + ahorro + "')].grupo";
        assertThat(get(ana, "/api/patrimonio").<List<String>>dato(suGrupo)).containsExactly("g-" + grupo);
        assertThat(evolucion("M1").<List<String>>dato("$.grupos[*].clave"))
                .containsExactlyInAnyOrder("CORRIENTE", "INVERSION", "DEUDA", "g-" + grupo);
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/patrimonio/grupos/" + grupo, null).estado()).isEqualTo(204);
        assertThat(get(ana, "/api/patrimonio").<List<String>>dato(suGrupo)).containsExactly("CORRIENTE");
    }

    @Test
    void cerrarPasaElSaldoYBloqueaLaCuenta() throws Exception {
        String cierre = "/api/cuenta/" + corriente + "/cierre";
        assertThat(enviar(ana, HttpMethod.POST, cierre, "{}").estado()).isEqualTo(400);
        Respuesta r = enviar(ana, HttpMethod.POST, cierre, "{\"cuentaDestinoId\":%d}".formatted(ahorro));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldo")).isEqualByComparingTo("0");
        assertThat(cifra("/api/cuenta/" + ahorro, "$.saldo")).isEqualByComparingTo("900");
        assertThat(cifra("/api/patrimonio", "$.neto")).isEqualByComparingTo("1100");
        assertThat(enviar(ana, HttpMethod.POST, "/api/cuenta/" + corriente + "/transacciones",
                gastoJson("1", HOY)).estado()).isEqualTo(409);
        cambiar("c-" + corriente, "{\"saldoActual\":5}", 409);
        assertThat(enviar(ana, HttpMethod.DELETE, cierre, null).estado()).isEqualTo(200);
        gasto(corriente, "1", HOY);
    }

    @Test
    void unaCuentaConPosicionesNoSeCierraYUnaCerradaNoLasAdmite() throws Exception {
        long otro = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Otro\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
        long posicion = posicion(broker, 300);
        assertThat(enviar(ana, HttpMethod.POST, "/api/cuenta/" + broker + "/cierre",
                "{\"cuentaDestinoId\":%d}".formatted(ahorro)).estado()).isEqualTo(409);
        assertThat(enviar(ana, HttpMethod.POST, "/api/cuenta/" + otro + "/cierre", "{}").estado()).isEqualTo(200);
        assertThat(enviar(ana, HttpMethod.PUT, "/api/inversion/" + posicion + "/cuenta",
                "{\"cuentaId\":%d}".formatted(otro)).estado()).isEqualTo(409);
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private Respuesta evolucion(String rango) throws Exception {
        Respuesta r = get(ana, "/api/patrimonio/evolucion?rango=" + rango);
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        return r;
    }

    private static BigDecimal valor(Respuesta r, String serie, LocalDate fecha) {
        int i = r.<List<String>>dato("$.fechas").indexOf(fecha.toString());
        assertThat(i).as(fecha + " en " + r.cuerpo()).isNotNegative();
        Object v = r.<List<Object>>dato(serie).get(i);
        return v == null ? null : new BigDecimal(v.toString());
    }

    /** Marca los datos de Ana como los que deja la migración: existían antes, sin saber cuánto. */
    private void comoSiVinieraDeAntes(String tabla, String columna) {
        sql.update("update " + tabla + " set " + columna + " = 1 where user_id = (select id from users where username = ?)",
                ana.usuario());
    }

    private BigDecimal cifra(String ruta, String dato) throws Exception {
        Respuesta r = get(ana, ruta);
        assertThat(r.estado()).as(ruta + " " + r.cuerpo()).isEqualTo(200);
        return new BigDecimal(r.<Object>dato(dato).toString());
    }

    private void cambiar(String clave, String json, int estado) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.PATCH, "/api/patrimonio/elementos/" + clave, json);
        assertThat(r.estado()).as(clave + " " + json + " " + r.cuerpo()).isEqualTo(estado);
    }

    private long posicion(long cuenta, int valor) throws Exception {
        return crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":100,"capitalTotal":%d,"cuentaId":%d}"""
                .formatted(fondos, valor, cuenta));
    }

    private long deuda() throws Exception {
        return crear(ana, "/api/deuda", """
                {"nombreDeuda":"Coche","importe":1000,"cantidadPagada":400,"acreedor":"Banco",
                 "frecuencia":"MENSUAL","cuota":100}""");
    }

    private void gasto(long cuenta, String importe, LocalDate fecha) throws Exception {
        crear(ana, "/api/cuenta/" + cuenta + "/transacciones", gastoJson(importe, fecha));
    }

    private String gastoJson(String importe, LocalDate fecha) {
        return "{\"tipoMovimiento\":\"GASTO\",\"categoriaId\":%d,\"importe\":%s,\"fecha\":\"%s\"}"
                .formatted(comida, importe, fecha);
    }
}
