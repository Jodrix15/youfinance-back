package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Enlazar recurrentes con su movimiento: qué queda pagado y que el gasto cuenta una sola vez. */
class PagosDeRecurrentesTest extends ApiTestBase {

    private Sesion ana;
    private long cuenta, casa, ocio, sueldo, alquiler, luz;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        cuenta = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Corriente\",\"saldoInicial\":5000}");
        casa = crear(ana, "/api/categoria", "{\"nombre\":\"Casa\",\"tipo\":\"GASTO\"}");
        ocio = crear(ana, "/api/categoria", "{\"nombre\":\"Ocio\",\"tipo\":\"GASTO\"}");
        sueldo = crear(ana, "/api/categoria", "{\"nombre\":\"Sueldo\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"ACTIVO\"}");
        alquiler = recurrente("Alquiler", "FIJO", "700", "2025-01-05");
        luz = recurrente("Luz", "VARIABLE", "50", "2025-01-10");
    }

    @Test
    void apuntarElPagoCreaUnSoloGastoYQuedaPagado() throws Exception {
        Respuesta r = apuntar(alquiler, "2026-03", "700", "2026-03-05");
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(201);
        assertThat(r.<List<String>>dato("$.pagos[*].mes")).containsExactly("2026-03");
        assertThat(r.<String>dato("$.pagos[0].descripcion")).isEqualTo("Alquiler");

        assertThat(cifra("/api/cuenta/" + cuenta, "$.saldo")).isEqualByComparingTo("4300");
        String marzo = "/api/transacciones?anio=2026&mes=3";
        assertThat(cifra(marzo, "$.totalElementos")).isEqualByComparingTo("1");
        assertThat(cifra(marzo, "$.gastos")).isEqualByComparingTo("700");
        assertThat(get(ana, marzo).<String>dato("$.contenido[0].pagoDe.nombre")).isEqualTo("Alquiler");
        assertThat(get(ana, "/api/transacciones/todas").<String>dato("$[0].pagoDe.mes")).isEqualTo("2026-03");
        // Los fijos del mes son los mismos que sin enlazar: el movimiento no se suma aparte.
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=3", "$.total")).isEqualByComparingTo("700");
        assertThat(cifra("/api/dashboard/flujo-caja?anio=2026", "$[2].gastos")).isEqualByComparingTo("700");

        // Repetirlo no crea otro gasto.
        assertThat(apuntar(alquiler, "2026-03", "700", "2026-03-06").estado()).isEqualTo(409);
        assertThat(cifra(marzo, "$.totalElementos")).isEqualByComparingTo("1");
    }

    @Test
    void enlazarUnoQueYaExisteNoCreaNadaYManaSuImporte() throws Exception {
        long recibo = gasto("ENDESA 0123", "61.40", "2026-04-02", casa);
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=3", "$.recurrentes")).isEqualByComparingTo("700");
        Respuesta r = enlazar(luz, "2026-03", recibo);
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        // El recibo de marzo se cargó en abril: en fijos cuenta en marzo; en el flujo, en abril.
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=3", "$.recurrentes")).isEqualByComparingTo("761.40");
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=4", "$.recurrentes")).isEqualByComparingTo("700");
        assertThat(cifra("/api/dashboard/flujo-caja?anio=2026", "$[2].gastos")).isEqualByComparingTo("0");
        assertThat(cifra("/api/dashboard/flujo-caja?anio=2026", "$[3].gastos")).isEqualByComparingTo("61.40");
        assertThat(cifra("/api/transacciones?anio=2026", "$.totalElementos")).isEqualByComparingTo("1");

        // Un movimiento paga una sola cosa.
        assertThat(enlazar(alquiler, "2026-03", recibo).estado()).isEqualTo(409);
        assertThat(enlazar(luz, "2026-04", recibo).estado()).isEqualTo(409);
    }

    @Test
    void borrarElMovimientoDejaElMesSinPagar() throws Exception {
        apuntar(alquiler, "2026-03", "700", "2026-03-05");
        apuntar(alquiler, "2026-04", "700", "2026-04-05");
        long marzo = movimientoDe(alquiler, "2026-03"), abril = movimientoDe(alquiler, "2026-04");
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/cuenta/" + cuenta + "/transacciones/" + marzo, null).estado())
                .isEqualTo(204);
        assertThat(pagados(alquiler)).containsExactly("2026-04");
        assertThat(enviar(ana, HttpMethod.POST, "/api/transacciones/borrado", "{\"ids\":[%d]}".formatted(abril)).estado())
                .isEqualTo(204);
        assertThat(pagados(alquiler)).isEmpty();
    }

    @Test
    void editarElMovimientoNoDejaUnPagoFalso() throws Exception {
        apuntar(luz, "2026-03", "60", "2026-03-10");
        long id = movimientoDe(luz, "2026-03");
        // El importe y una fecha cercana siguen siendo ese pago, con los datos nuevos.
        editar(id, "\"importe\":65,\"fecha\":\"2026-04-01\"");
        assertThat(cifra("/api/recurrente/" + luz, "$.pagos[0].importe")).isEqualByComparingTo("65");
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=3", "$.recurrentes")).isEqualByComparingTo("765");
        // Otra época ya no.
        editar(id, "\"fecha\":\"2026-05-01\"");
        assertThat(pagados(luz)).isEmpty();
        assertThat(cifra("/api/transacciones?anio=2026", "$.totalElementos")).isEqualByComparingTo("1");

        // Ni un ingreso ni una transferencia pagan un recibo.
        long otraCuenta = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Ahorro\",\"saldoInicial\":0}");
        for (String cambio : List.of("\"tipoMovimiento\":\"INGRESO\",\"categoriaId\":" + sueldo,
                "\"tipoMovimiento\":\"TRANSFERENCIA\",\"cuentaDestinoId\":" + otraCuenta)) {
            long gasto = gasto("Luz", "50", "2026-06-10", casa);
            assertThat(enlazar(luz, "2026-06", gasto).estado()).isEqualTo(200);
            Respuesta r = enviar(ana, HttpMethod.PUT, "/api/cuenta/" + cuenta + "/transacciones/" + gasto,
                    "{%s,\"importe\":50,\"fecha\":\"2026-06-10\"}".formatted(cambio));
            assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
            assertThat(pagados(luz)).as(cambio).isEmpty();
        }
    }

    @Test
    void quitarElEnlaceOBorrarElRecurrenteConservaElMovimiento() throws Exception {
        apuntar(alquiler, "2026-03", "700", "2026-03-05");
        apuntar(alquiler, "2026-04", "700", "2026-04-05");
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/recurrente/" + alquiler + "/pagos/2026-03", null).estado())
                .isEqualTo(204);
        assertThat(pagados(alquiler)).containsExactly("2026-04");
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/recurrente/" + alquiler, null).estado()).isEqualTo(204);
        assertThat(cifra("/api/transacciones?anio=2026", "$.totalElementos")).isEqualByComparingTo("2");
        assertThat(get(ana, "/api/transacciones?anio=2026").<List<?>>dato("$.contenido[?(@.pagoDe != null)]")).isEmpty();
        assertThat(cifra("/api/cuenta/" + cuenta, "$.saldo")).isEqualByComparingTo("3600");
    }

    @Test
    void soloSePagaUnMesQueTocaYConUnGastoCercano() throws Exception {
        assertThat(apuntar(alquiler, "2024-12", "700", "2024-12-05").estado()).as("antes del alta").isEqualTo(400);
        assertThat(apuntar(alquiler, "2026-03", "700", "2026-05-05").estado()).as("fecha lejana").isEqualTo(400);
        assertThat(apuntar(alquiler, "2026-03", "0", "2026-03-05").estado()).isEqualTo(400);
        assertThat(cifra("/api/transacciones", "$.totalElementos")).as("no deja gastos a medias").isEqualByComparingTo("0");
        long ingreso = crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"INGRESO","categoriaId":%d,"importe":700,"fecha":"2026-03-05"}""".formatted(sueldo));
        assertThat(enlazar(alquiler, "2026-03", ingreso).estado()).isEqualTo(400);
        assertThat(enlazar(alquiler, "2026-03", 999_999_999L).estado()).isEqualTo(404);
    }

    @Test
    void partirElMovimientoNoCambiaLoPagado() throws Exception {
        apuntar(alquiler, "2026-03", "700", "2026-03-05");
        long id = movimientoDe(alquiler, "2026-03");
        partir(id, casa, "600", ocio, "100");
        assertThat(pagados(alquiler)).containsExactly("2026-03");
        assertThat(cifra("/api/recurrente/" + alquiler, "$.pagos[0].importe")).isEqualByComparingTo("700");
        assertThat(cifra("/api/recurrente/" + alquiler, "$.pagos[0].movimientos")).isEqualByComparingTo("2");
        assertThat(cifra("/api/dashboard/gastos-fijos?anio=2026&mes=3", "$.recurrentes")).isEqualByComparingTo("700");
        assertThat(cifra("/api/dashboard/flujo-caja?anio=2026", "$[2].gastos")).isEqualByComparingTo("700");
        // Ninguna parte queda suelta: se contaría aparte de los gastos fijos.
        assertThat(get(ana, "/api/transacciones?anio=2026").<List<?>>dato("$.contenido[?(@.pagoDe == null)]")).isEmpty();

        // Y otra vez, sobre una parte.
        partir(id, casa, "550", ocio, "50");
        assertThat(cifra("/api/recurrente/" + alquiler, "$.pagos[0].importe")).isEqualByComparingTo("700");
        assertThat(cifra("/api/recurrente/" + alquiler, "$.pagos[0].movimientos")).isEqualByComparingTo("3");

        // Se puede soltar una sola parte, borrar otra, y quitar el enlace entero.
        assertThat(enviar(ana, HttpMethod.DELETE,
                "/api/recurrente/" + alquiler + "/pagos/2026-03?transaccionId=" + id, null).estado()).isEqualTo(204);
        assertThat(cifra("/api/recurrente/" + alquiler, "$.pagos[0].importe")).isEqualByComparingTo("150");
        long otra = movimientoDe(alquiler, "2026-03");
        assertThat(enviar(ana, HttpMethod.POST, "/api/transacciones/borrado", "{\"ids\":[%d]}".formatted(otra)).estado())
                .isEqualTo(204);
        assertThat(pagados(alquiler)).containsExactly("2026-03");
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/recurrente/" + alquiler + "/pagos/2026-03", null).estado())
                .isEqualTo(204);
        assertThat(pagados(alquiler)).isEmpty();
    }

    @Test
    void enUnaCuentaCerradaNoSeApuntaPeroLoAntiguoSeEnlaza() throws Exception {
        long recibo = gasto("Alquiler", "5000", "2026-03-05", casa);
        Respuesta cierre = enviar(ana, HttpMethod.POST, "/api/cuenta/" + cuenta + "/cierre", "{}");
        assertThat(cierre.estado()).as(cierre.cuerpo()).isEqualTo(200);
        assertThat(apuntar(alquiler, "2026-04", "700", "2026-04-05").estado()).isEqualTo(409);
        assertThat(pagados(alquiler)).isEmpty();
        assertThat(enlazar(alquiler, "2026-03", recibo).estado()).isEqualTo(200);
        assertThat(cifra("/api/cuenta/" + cuenta, "$.saldo")).isEqualByComparingTo("0");
    }

    @Test
    void losCandidatosVanDeMasAMenosParecidoYNoSeEnlazanSolos() throws Exception {
        gasto("Cena", "35", "2026-03-06", ocio);
        long recibo = gasto("RECIBO ALQUILER 0045", "715", "2026-03-04", casa);
        gasto("Muy lejos", "700", "2026-06-05", casa);
        Respuesta r = get(ana, "/api/recurrente/" + alquiler + "/pagos/2026-03/candidatos");
        assertThat(r.<List<String>>dato("$[*].descripcion")).containsExactly("RECIBO ALQUILER 0045", "Cena");
        assertThat(r.<List<Boolean>>dato("$[*].sugerido")).containsExactly(true, false);
        assertThat(pagados(alquiler)).isEmpty();

        enlazar(alquiler, "2026-03", recibo);
        assertThat(get(ana, "/api/recurrente/" + alquiler + "/pagos/2026-04/candidatos").cuerpo())
                .doesNotContain("RECIBO ALQUILER");
    }

    @Test
    void lasSugerenciasDelMesNoRepitenMovimientoYAprendenDelTextoYaEnlazado() throws Exception {
        long gimnasio = recurrente("Gimnasio", "FIJO", "700", "2025-01-05");
        long marzo = gasto("ENDESA FACTURA 001", "61", "2026-03-11", casa);
        gasto("Alquiler piso", "700", "2026-03-05", casa);
        Respuesta antes = get(ana, "/api/recurrente/sugerencias?mes=2026-03");
        // Los dos cuestan 700, pero el gasto lleva el nombre del alquiler.
        assertThat(ids(antes)).containsExactly((int) alquiler);
        assertThat(ids(antes)).doesNotContain((int) gimnasio, (int) luz);

        enlazar(luz, "2026-03", marzo);
        gasto("ENDESA FACTURA 002", "58", "2026-04-12", casa);
        assertThat(ids(get(ana, "/api/recurrente/sugerencias?mes=2026-04"))).containsExactly((int) luz);
        assertThat(pagados(luz)).containsExactly("2026-03");
    }

    @Test
    void elPagoYaApuntadoSaleComoRepetidoAlImportarElBanco() throws Exception {
        apuntar(alquiler, "2026-03", "700", "2026-03-05");
        gasto("Cena", "35", "2026-03-05", ocio);
        Respuesta r = enviar(ana, multipart("/api/cuenta/" + cuenta + "/importacion/lectura")
                .file(new MockMultipartFile("archivo", "m.csv", "text/csv",
                        "Fecha;Concepto;Importe\n07/03/2026;RECIBO;-700,00\n07/03/2026;CENA;-35,00\n".getBytes())));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        // El del alquiler, aunque el banco lo cargue dos días después; el resto, solo si coincide el día.
        assertThat(r.<List<Boolean>>dato("$.movimientos[*].posibleRepetido")).containsExactly(true, false);
    }

    @Test
    void elImporteActualDeUnVariableEsElUltimoPagado() throws Exception {
        assertThat(cifra("/api/recurrente/" + luz, "$.importeActual")).isEqualByComparingTo("50");
        String mes = java.time.YearMonth.now().toString();
        assertThat(apuntar(luz, mes, "72.10", mes + "-01").estado()).isEqualTo(201);
        assertThat(cifra("/api/recurrente/" + luz, "$.importeActual")).isEqualByComparingTo("72.10");
        assertThat(get(ana, "/api/recurrente/" + luz).<List<?>>dato("$.historial")).as("no toca los precios").hasSize(1);
    }

    private List<Integer> ids(Respuesta sugerencias) {
        return sugerencias.dato("$[*].recurrenteId");
    }

    private long recurrente(String nombre, String tipo, String importe, String alta) throws Exception {
        return crear(ana, "/api/recurrente", """
                {"nombre":"%s","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL","tipoImporte":"%s",
                 "fechaPrimerPago":"%s","importeInicial":%s}""".formatted(nombre, casa, tipo, alta, importe));
    }

    private long gasto(String texto, String importe, String fecha, long categoria) throws Exception {
        return crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"GASTO","categoriaId":%d,"importe":%s,"descripcion":"%s","fecha":"%s"}"""
                .formatted(categoria, importe, texto, fecha));
    }

    private Respuesta apuntar(long recurrente, String mes, String importe, String fecha) throws Exception {
        return enviar(ana, HttpMethod.POST, "/api/recurrente/" + recurrente + "/pagos",
                "{\"mes\":\"%s\",\"cuentaId\":%d,\"importe\":%s,\"fecha\":\"%s\"}".formatted(mes, cuenta, importe, fecha));
    }

    private Respuesta enlazar(long recurrente, String mes, long movimiento) throws Exception {
        return enviar(ana, HttpMethod.PUT, "/api/recurrente/" + recurrente + "/pagos/" + mes,
                "{\"transaccionId\":%d}".formatted(movimiento));
    }

    private void partir(long id, long categoria1, String importe1, long categoria2, String importe2) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/transacciones/" + id + "/partes",
                "{\"partes\":[{\"categoriaId\":%d,\"importe\":%s},{\"categoriaId\":%d,\"importe\":%s}]}"
                        .formatted(categoria1, importe1, categoria2, importe2));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(204);
    }

    private void editar(long id, String cambios) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.PATCH, "/api/transacciones", "{\"ids\":[%d],%s}".formatted(id, cambios));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(204);
    }

    private List<String> pagados(long recurrente) throws Exception {
        return get(ana, "/api/recurrente/" + recurrente).dato("$.pagos[*].mes");
    }

    private long movimientoDe(long recurrente, String mes) throws Exception {
        List<Integer> ids = get(ana, "/api/recurrente/" + recurrente)
                .dato("$.pagos[?(@.mes == '%s')].transaccionId".formatted(mes));
        return ids.get(0);
    }

    private BigDecimal cifra(String ruta, String dato) throws Exception {
        Respuesta r = get(ana, ruta);
        assertThat(r.estado()).as(ruta + " " + r.cuerpo()).isEqualTo(200);
        return new BigDecimal(r.<Object>dato(dato).toString());
    }
}
