package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Lo que le deben: mueve el saldo de la cuenta, pero no es gasto al prestarlo ni ingreso al volver. */
class PrestamosTest extends ApiTestBase {

    private static final String TOTALES = "/api/transacciones?size=50&desde=2026-03-01&hasta=2026-03-31";

    private Sesion ana;
    private long cuenta, broker, comida, sueldo;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        cuenta = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Banco\",\"saldoInicial\":1000}");
        broker = crear(ana, "/api/cuenta",
                "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":500,\"tipo\":\"INVERSION\",\"plataforma\":\"BROKER\"}");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        sueldo = crear(ana, "/api/categoria", "{\"nombre\":\"Sueldo\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"ACTIVO\"}");
    }

    private Respuesta post(String ruta, String json) throws Exception {
        return enviar(ana, HttpMethod.POST, ruta, json);
    }

    private static Respuesta bien(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo()).isBetween(200, 204);
        return r;
    }

    private static void mal(Respuesta r, String motivo) {
        assertThat(r.estado()).as(r.cuerpo()).isIn(400, 409);
        assertThat(r.cuerpo()).contains(motivo);
    }

    private static String movimiento(String tipo, long categoria, String importe) {
        return """
                {"tipoMovimiento":"%s","categoriaId":%d,"importe":%s,"descripcion":"Cena","fecha":"2026-03-10"}"""
                .formatted(tipo, categoria, importe);
    }

    private long apuntar(String tipo, long categoria, String importe) throws Exception {
        return crear(ana, "/api/cuenta/" + cuenta + "/transacciones", movimiento(tipo, categoria, importe));
    }

    private static String personas(String... quienEImporte) {
        StringBuilder json = new StringBuilder("{\"personas\":[");
        for (int i = 0; i < quienEImporte.length; i += 2) {
            json.append(i == 0 ? "" : ",").append("{\"quien\":\"%s\",\"importe\":%s}"
                    .formatted(quienEImporte[i], quienEImporte[i + 1]));
        }
        return json + "]}";
    }

    private static String prestamo(String quien, String importe, Long cuenta) {
        return """
                {"quien":"%s","importe":%s,"fecha":"2026-03-10","prevista":"2026-04-01","cuentaId":%s}"""
                .formatted(quien, importe, cuenta);
    }

    private static void igual(Object valor, String esperado) {
        assertThat(new BigDecimal(valor.toString())).isEqualByComparingTo(esperado);
    }

    private void comprueba(String saldo, String gastos, String ingresos) throws Exception {
        igual(get(ana, "/api/cuenta/" + cuenta).dato("$.saldo"), saldo);
        Respuesta r = get(ana, TOTALES);
        igual(r.dato("$.gastos"), gastos);
        igual(r.dato("$.ingresos"), ingresos);
    }

    private long idDe(String quien) throws Exception {
        List<Integer> ids = get(ana, "/api/prestamo").dato("$[?(@.quien=='" + quien + "')].id");
        return ids.get(0);
    }

    private void debe(String quien, String pendiente) throws Exception {
        List<Object> v = get(ana, "/api/prestamo").dato("$[?(@.quien=='" + quien + "')].pendiente");
        igual(v.get(0), pendiente);
    }

    @Test
    void prestarYCobrarMuevenElSaldoPeroNoSonGastoNiIngreso() throws Exception {
        Respuesta r = bien(post("/api/prestamo", prestamo("Pablo", "200", cuenta)));
        assertThat(r.<String>dato("$.movimiento.descripcion")).isEqualTo("Préstamo a Pablo");
        long pablo = r.id();
        comprueba("800", "0", "0");
        mal(post("/api/prestamo/" + pablo + "/cobro",
                "{\"cuentaId\":%d,\"importe\":200.01,\"fecha\":\"2026-03-20\"}".formatted(cuenta)), "no puede devolverte más");
        bien(post("/api/prestamo/" + pablo + "/cobro",
                "{\"cuentaId\":%d,\"importe\":150,\"fecha\":\"2026-03-20\"}".formatted(cuenta)));
        comprueba("950", "0", "0");
        debe("Pablo", "50");
        assertThat(get(ana, "/api/dashboard/gastos-categoria?anio=2026").<List<?>>dato("$")).isEmpty();
        // Sin movimiento no cambia ningún saldo.
        bien(post("/api/prestamo", prestamo("Marta", "30", null)));
        comprueba("950", "0", "0");
    }

    @Test
    void deUnGastoRepartidoSoloCuentaLaPartePropia() throws Exception {
        long cena = apuntar("GASTO", comida, "96");
        mal(post("/api/transacciones/" + cena + "/prestamos", personas("Laura", "50", "Marc", "46.01")), "más de lo que pagaste");
        bien(post("/api/transacciones/" + cena + "/prestamos", personas("Laura", "24", "Marc", "24")));
        mal(post("/api/transacciones/" + cena + "/prestamos", personas("Eva", "48.01")), "más de lo que pagaste");
        comprueba("904", "48", "0");
        Respuesta r = get(ana, "/api/transacciones/todas");
        igual(r.dato("$[0].propio"), "-48");
        assertThat(r.<List<String>>dato("$[0].deben[*].quien")).containsExactly("Laura", "Marc");
        igual(get(ana, "/api/dashboard/gastos-categoria?anio=2026").dato("$[0].total"), "48");
        // Y no se puede dejar por debajo de lo que le deben, partir ni convertir en otra cosa.
        String ruta = "/api/cuenta/" + cuenta + "/transacciones/" + cena;
        mal(enviar(ana, HttpMethod.PUT, ruta, movimiento("GASTO", comida, "47")), "te deben 48,00");
        mal(enviar(ana, HttpMethod.PUT, ruta, movimiento("INGRESO", sueldo, "96")), "Me deben");
        mal(post("/api/transacciones/" + cena + "/partes",
                "{\"partes\":[{\"categoriaId\":%1$d,\"importe\":90},{\"categoriaId\":%1$d,\"importe\":6}]}".formatted(comida)), "Me deben");
        bien(enviar(ana, HttpMethod.PUT, ruta, movimiento("GASTO", comida, "100")));
        comprueba("900", "52", "0");
        mal(post("/api/transacciones/" + apuntar("INGRESO", sueldo, "10") + "/prestamos", personas("Eva", "1")), "Solo");
    }

    @Test
    void alCrearElGastoSeReparteEnLaMismaPeticionOTodoONada() throws Exception {
        String conDeben = movimiento("GASTO", comida, "60").replace("}", ",\"deben\":[{\"quien\":\"Marc\",\"importe\":%s}]}");
        mal(post("/api/cuenta/" + cuenta + "/transacciones", conDeben.formatted("61")), "más de lo que pagaste");
        comprueba("1000", "0", "0");
        bien(post("/api/cuenta/" + cuenta + "/transacciones", conDeben.formatted("45")));
        comprueba("940", "15", "0");
        debe("Marc", "45");
    }

    @Test
    void unIngresoYaApuntadoPuedeSerLaDevolucion() throws Exception {
        long cena = apuntar("GASTO", comida, "96");
        bien(post("/api/transacciones/" + cena + "/prestamos", personas("Laura", "24", "Marc", "24")));
        long bizum = apuntar("INGRESO", sueldo, "20");
        comprueba("924", "48", "20");
        String laura = "/api/prestamo/" + idDe("Laura"), marc = "/api/prestamo/" + idDe("Marc");
        mal(post(laura + "/cobro", "{\"transaccionId\":%d}".formatted(cena)), "ingreso");
        bien(post(laura + "/cobro", "{\"transaccionId\":%d}".formatted(bizum)));
        mal(post(marc + "/cobro", "{\"transaccionId\":%d}".formatted(bizum)), "otro préstamo");
        comprueba("924", "48", "0");
        debe("Laura", "4");
        assertThat(get(ana, TOTALES + "&tipo=INGRESO").<String>dato("$.contenido[0].devolucionDe.quien")).isEqualTo("Laura");
        // Puede subir hasta lo que debía, no más.
        String ruta = "/api/cuenta/" + cuenta + "/transacciones/" + bizum;
        mal(enviar(ana, HttpMethod.PUT, ruta, movimiento("INGRESO", sueldo, "24.01")), "te debía 24,00");
        bien(enviar(ana, HttpMethod.PUT, ruta, movimiento("INGRESO", sueldo, "24")));
        debe("Laura", "0");
        bien(enviar(ana, HttpMethod.DELETE, laura + "/cobro/" + bizum, null));
        comprueba("928", "48", "24");
        debe("Laura", "24");
    }

    @Test
    void loDadoPorPerdidoPasaASerGastoSinTocarElSaldo() throws Exception {
        long cena = apuntar("GASTO", comida, "96");
        bien(post("/api/transacciones/" + cena + "/prestamos", personas("Laura", "40")));
        String laura = "/api/prestamo/" + idDe("Laura");
        bien(post(laura + "/cobro", "{\"cuentaId\":%d,\"importe\":10,\"fecha\":\"2026-03-20\"}".formatted(cuenta)));
        igual(bien(post(laura + "/perdido", null)).dato("$.perdido"), "30");
        comprueba("914", "86", "0");
        debe("Laura", "0");
        mal(post(laura + "/cobro", "{\"cuentaId\":%d,\"importe\":1,\"fecha\":\"2026-03-20\"}".formatted(cuenta)), "perdido");
        bien(enviar(ana, HttpMethod.DELETE, laura + "/perdido", null));
        comprueba("914", "56", "0");
    }

    @Test
    void borrarElPrestamoDejaSusMovimientosYBorrarUnMovimientoNoLoBorra() throws Exception {
        long pablo = bien(post("/api/prestamo", prestamo("Pablo", "200", cuenta))).id();
        long gasto = ((Number) get(ana, "/api/prestamo").dato("$[0].movimiento.id")).longValue();
        Respuesta cobrado = bien(post("/api/prestamo/" + pablo + "/cobro",
                "{\"cuentaId\":%d,\"importe\":50,\"fecha\":\"2026-03-20\"}".formatted(cuenta)));
        long ingreso = ((Number) cobrado.dato("$.cobros[0].id")).longValue();
        bien(post("/api/transacciones/borrado", "{\"ids\":[%d]}".formatted(ingreso)));
        debe("Pablo", "200");
        bien(post("/api/transacciones/borrado", "{\"ids\":[%d]}".formatted(gasto)));
        assertThat(get(ana, "/api/prestamo").<Object>dato("$[0].movimiento")).isNull();
        comprueba("1000", "0", "0");

        long eva = bien(post("/api/prestamo", prestamo("Eva", "70", cuenta))).id();
        comprueba("930", "0", "0");
        bien(enviar(ana, HttpMethod.DELETE, "/api/prestamo/" + eva, null));
        comprueba("930", "70", "0");
    }

    /** Al quitar la devolución queda un ingreso sin categoría: cuenta igual en Ingresos que en el resto. */
    @Test
    void unIngresoSinCategoriaCuentaEnIngresos() throws Exception {
        long pablo = bien(post("/api/prestamo", prestamo("Pablo", "200", cuenta))).id();
        Respuesta cobrado = bien(post("/api/prestamo/" + pablo + "/cobro",
                "{\"cuentaId\":%d,\"importe\":50,\"fecha\":\"2026-03-20\"}".formatted(cuenta)));
        igual(get(ana, "/api/ingresos/resumen").dato("$.total"), "0");
        bien(enviar(ana, HttpMethod.DELETE,
                "/api/prestamo/" + pablo + "/cobro/" + cobrado.<Integer>dato("$.cobros[0].id"), null));
        comprueba("850", "0", "50");
        igual(get(ana, "/api/ingresos/resumen").dato("$.total"), "50");
        igual(get(ana, "/api/ingresos/por-categoria").dato("$[0].total"), "50");
    }

    @Test
    void alEditarloCambiaElMovimientoQueSeApuntoConEl() throws Exception {
        long pablo = bien(post("/api/prestamo", prestamo("Pablo", "200", cuenta))).id();
        Respuesta r = bien(enviar(ana, HttpMethod.PUT, "/api/prestamo/" + pablo, prestamo("Pablo M.", "150", null)));
        igual(r.dato("$.movimiento.importe"), "-150");
        assertThat(r.<String>dato("$.movimiento.descripcion")).isEqualTo("Préstamo a Pablo M.");
        comprueba("850", "0", "0");
        // El de una cena no: el gasto es suyo y solo cambia qué parte le deben.
        long cena = apuntar("GASTO", comida, "96");
        bien(post("/api/transacciones/" + cena + "/prestamos", personas("Laura", "24", "Marc", "24")));
        String laura = "/api/prestamo/" + idDe("Laura");
        mal(enviar(ana, HttpMethod.PUT, laura, prestamo("Laura", "72.01", null)), "72,00");
        bien(enviar(ana, HttpMethod.PUT, laura, prestamo("Laura", "30", null)));
        comprueba("754", "42", "0");
        bien(post(laura + "/cobro", "{\"cuentaId\":%d,\"importe\":20,\"fecha\":\"2026-03-20\"}".formatted(cuenta)));
        mal(enviar(ana, HttpMethod.PUT, laura, prestamo("Laura", "19", null)), "Ya te ha devuelto 20,00");
    }

    @Test
    void niSaleNiVuelveAUnaCuentaDeInversion() throws Exception {
        mal(post("/api/prestamo", prestamo("Pablo", "20", broker)), "cuenta corriente");
        assertThat(get(ana, "/api/prestamo").<List<?>>dato("$")).isEmpty();
        mal(post("/api/prestamo", prestamo("Pablo", "20", null).replace("2026-04-01", "2026-03-09")), "fechas");
    }
}
