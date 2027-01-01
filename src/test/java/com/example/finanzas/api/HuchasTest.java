package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Las huchas reparten el saldo de una cuenta sin cambiarlo. */
class HuchasTest extends ApiTestBase {

    private static final String HOY = LocalDate.now().toString();

    private Sesion ana;
    private long cuenta, otra, comida, viaje, regalos;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        cuenta = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Banco\",\"saldoInicial\":1000}");
        otra = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Otra\",\"saldoInicial\":50}");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        bien(post("/api/hucha", nuevas(nueva(cuenta, "Viaje", "\"guardado\":300"), nueva(cuenta, "Regalos", "\"guardado\":0"))));
        viaje = id("Viaje");
        regalos = id("Regalos");
    }

    private static String nueva(long cuenta, String nombre, String resto) {
        String opciones = "";
        for (String opcion : List.of("bajaAlGastar", "faltaEnElSaldo", "todaLaCuenta")) {
            opciones += resto.contains(opcion) ? "" : ",\"" + opcion + "\":false";
        }
        return "{\"cuentaId\":%d,\"nombre\":\"%s\",\"imagen\":\"viaje\",%s%s}".formatted(cuenta, nombre, resto, opciones);
    }

    private static String nuevas(String... huchas) {
        return "{\"huchas\":[" + String.join(",", huchas) + "]}";
    }

    private Respuesta post(String ruta, String json) throws Exception {
        return enviar(ana, HttpMethod.POST, ruta, json);
    }

    private static void bien(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo()).isBetween(200, 204);
    }

    private static void mal(Respuesta r, String motivo) {
        assertThat(r.estado()).as(r.cuerpo()).isIn(400, 409);
        assertThat(r.cuerpo()).contains(motivo);
    }

    private long id(String nombre) throws Exception {
        List<Integer> ids = get(ana, "/api/hucha").dato("$.huchas[?(@.nombre=='" + nombre + "')].id");
        return ids.get(0);
    }

    private BigDecimal dato(long hucha, String campo) throws Exception {
        List<Object> v = get(ana, "/api/hucha").dato("$.huchas[?(@.id==" + hucha + ")]." + campo);
        return new BigDecimal(v.get(0).toString());
    }

    private void comprueba(String saldo, String libre, String enViaje) throws Exception {
        List<Object> f = get(ana, "/api/hucha").dato("$.cuentas[?(@.id==" + cuenta + ")]['saldo','libre']");
        java.util.Map<?, ?> c = (java.util.Map<?, ?>) f.get(0);
        assertThat(new BigDecimal(c.get("saldo").toString())).as("saldo").isEqualByComparingTo(saldo);
        assertThat(new BigDecimal(c.get("libre").toString())).as("libre").isEqualByComparingTo(libre);
        assertThat(dato(viaje, "disponible")).as("viaje").isEqualByComparingTo(enViaje);
        assertThat(new BigDecimal(get(ana, "/api/cuenta/" + cuenta).dato("$.saldo").toString())).isEqualByComparingTo(saldo);
    }

    private Respuesta asignar(Long desde, Long hacia, String importe) throws Exception {
        return post("/api/hucha/asignacion", """
                {"desdeHuchaId":%s,"aHuchaId":%s,"importe":%s,"fecha":"%s","enPresupuesto":true}"""
                .formatted(desde, hacia, importe, HOY));
    }

    private String gasto(String importe, Object hucha) {
        return """
                {"tipoMovimiento":"GASTO","categoriaId":%d,"importe":%s,"fecha":"%s","huchaId":%s}"""
                .formatted(comida, importe, HOY, hucha);
    }

    @Test
    void asignarNoCambiaElSaldoNiElPatrimonio() throws Exception {
        String patrimonio = get(ana, "/api/patrimonio").cuerpo();
        String dashboard = get(ana, "/api/dashboard/resumen").cuerpo();
        comprueba("1000", "700", "300");
        bien(asignar(null, viaje, "200"));
        comprueba("1000", "500", "500");
        bien(asignar(viaje, regalos, "50.50"));
        comprueba("1000", "500", "449.50");
        bien(asignar(viaje, null, "49.50"));
        comprueba("1000", "549.50", "400");
        assertThat(new BigDecimal(get(ana, "/api/hucha").dato("$.apartadoMes").toString())).isEqualByComparingTo("150.50");
        assertThat(get(ana, "/api/patrimonio").cuerpo()).isEqualTo(patrimonio);
        assertThat(get(ana, "/api/dashboard/resumen").cuerpo()).isEqualTo(dashboard);
        assertThat(get(ana, "/api/transacciones").<Integer>dato("$.totalElementos")).isZero();
    }

    @Test
    void enLaCuentaSalenTodosLosMovimientosDeSusHuchas() throws Exception {
        for (int i = 0; i < 12; i++) {
            bien(asignar(null, viaje, "1"));
        }
        // Los 12 y lo que había al crear la hucha.
        assertThat(get(ana, "/api/hucha/cuenta/" + cuenta + "/movimientos").<List<String>>dato("$[*].huchaNombre")).hasSize(13);
    }

    @Test
    void noSeAsignaLoQueNoHay() throws Exception {
        mal(asignar(null, viaje, "700.01"), "700,00 libres");
        mal(asignar(viaje, null, "300.01"), "solo hay 300,00");
        mal(asignar(null, null, "1"), "Elige una hucha");
        mal(asignar(viaje, viaje, "1"), "no pueden ser el mismo");
        mal(asignar(null, viaje, "-5"), "mayor que cero");
        bien(post("/api/hucha", nuevas(nueva(otra, "Coche", "\"guardado\":10"))));
        mal(asignar(viaje, id("Coche"), "5"), "no está en esa cuenta");
        comprueba("1000", "700", "300");
    }

    @Test
    void borrarUnTraspasoLoDeshaceEnLasDos() throws Exception {
        bien(asignar(viaje, regalos, "100"));
        Respuesta a = get(ana, "/api/hucha/" + regalos + "/actividad");
        assertThat(a.<String>dato("$.apuntes[0].otraHucha")).isEqualTo("Viaje");
        Respuesta deCuenta = get(ana, "/api/hucha/cuenta/" + cuenta + "/movimientos");
        assertThat(deCuenta.<List<String>>dato("$[*].huchaNombre")).containsExactly("Regalos", "Viaje");
        assertThat(deCuenta.<String>dato("$[0].desde")).isEqualTo("Viaje");
        int movimiento = a.dato("$.apuntes[0].movimientoId");
        bien(asignar(regalos, null, "60"));
        mal(enviar(ana, HttpMethod.DELETE, "/api/hucha/movimiento/" + movimiento, null), "solo hay 40,00");
        bien(asignar(null, regalos, "60"));
        bien(enviar(ana, HttpMethod.DELETE, "/api/hucha/movimiento/" + movimiento, null));
        assertThat(dato(regalos, "disponible")).isEqualByComparingTo("0");
        comprueba("1000", "700", "300");
    }

    @Test
    void unGastoPagadoConUnaHuchaBajaLaHuchaYNoLoLibre() throws Exception {
        String base = "/api/cuenta/" + cuenta + "/transacciones";
        mal(post(base, gasto("300.01", viaje)), "solo hay 300,00");
        long g = crear(ana, base, gasto("120", viaje));
        comprueba("880", "700", "180");
        assertThat(get(ana, "/api/transacciones").<String>dato("$.contenido[0].huchaNombre")).isEqualTo("Viaje");

        // Sin mandar la hucha se queda como está, y se comprueba que llega.
        bien(enviar(ana, HttpMethod.PUT, base + "/" + g, gasto("250", null)));
        comprueba("750", "700", "50");
        mal(enviar(ana, HttpMethod.PUT, base + "/" + g, gasto("301", null)), "solo hay 50,00");
        bien(post("/api/transacciones/" + g + "/partes",
                "{\"partes\":[{\"categoriaId\":%1$d,\"importe\":100},{\"categoriaId\":%1$d,\"importe\":150}]}".formatted(comida)));
        comprueba("750", "700", "50");
        bien(enviar(ana, HttpMethod.PUT, base + "/" + g, gasto("100", 0)));
        comprueba("750", "600", "150");

        // En otra cuenta deja de ser de la hucha.
        bien(enviar(ana, HttpMethod.PUT, base + "/" + g, gasto("100", viaje)));
        bien(enviar(ana, HttpMethod.PATCH, "/api/transacciones", "{\"ids\":[%d],\"cuentaId\":%d}".formatted(g, otra)));
        comprueba("850", "700", "150");
        mal(post("/api/cuenta/" + otra + "/transacciones", gasto("1", viaje)), "no está en esa cuenta");
        mal(post(base, """
                {"tipoMovimiento":"TRANSFERENCIA","cuentaDestinoId":%d,"importe":1,"fecha":"%s","huchaId":%d}"""
                .formatted(otra, HOY, viaje)), "Solo un gasto");
    }

    @Test
    void importarHaciaUnaHuchaNoCambiaElSaldo() throws Exception {
        String ruta = "/api/cuenta/" + cuenta + "/importacion";
        String linea = "{\"fecha\":\"2026-01-10\",\"importe\":%s,\"descripcion\":\"%s\",%s}";
        bien(post(ruta, "{\"movimientos\":[" + String.join(",",
                linea.formatted("-150", "A la hucha", "\"huchaId\":" + viaje),
                linea.formatted("40", "De la hucha", "\"huchaId\":" + viaje),
                linea.formatted("-30", "Café", "\"categoriaId\":" + comida)) + "]}"));
        comprueba("970", "560", "410");
        mal(post(ruta, "{\"movimientos\":[" + linea.formatted("410.01", "x", "\"huchaId\":" + viaje) + "]}"), "solo hay 410,00");
        mal(post(ruta, "{\"movimientos\":[" + linea.formatted("-1", "x", "\"huchaId\":%d,\"categoriaId\":%d".formatted(viaje, comida)) + "]}"),
                "una sola cosa");
        // Si una línea falla no entra ninguna, tampoco las que no son de huchas.
        mal(post(ruta, "{\"movimientos\":[" + linea.formatted("-5", "Pan", "\"categoriaId\":" + comida) + ","
                + linea.formatted("999", "x", "\"huchaId\":" + viaje) + "]}"), "solo hay 410,00");
        comprueba("970", "560", "410");

        // Al volver a leer el extracto, lo ya importado sale como posible repetido, una sola vez.
        Respuesta csv = enviar(ana, multipart(ruta + "/lectura").file(new MockMultipartFile("archivo", "m.csv", "text/csv",
                "Fecha;Concepto;Importe\n11/01/2026;A la hucha;-150\n11/01/2026;Otra;-150\n10/01/2026;De la hucha;40\n10/01/2026;Al reves;150".getBytes())));
        assertThat(csv.<List<Boolean>>dato("$.movimientos[*].posibleRepetido")).containsExactly(true, false, true, false);

        // También si el banco trae la línea de la hucha, con el signo contrario al de la cuenta.
        csv = enviar(ana, multipart(ruta + "/lectura").file(new MockMultipartFile("archivo", "m.csv", "text/csv",
                "Fecha;Concepto;Importe\n10/01/2026;A la hucha;150\n10/01/2026;Otra cosa;150".getBytes())));
        assertThat(csv.<List<Boolean>>dato("$.movimientos[*].posibleRepetido")).containsExactly(true, false);
    }

    @Test
    void crearCompruebaElDineroYLaCuenta() throws Exception {
        mal(post("/api/hucha", nuevas(nueva(cuenta, "A", "\"guardado\":500"), nueva(cuenta, "B", "\"guardado\":201"))), "200,00 libres");
        mal(post("/api/hucha", nuevas(nueva(cuenta, "A", "\"fechaMeta\":\"2027-06\""))), "hace falta una meta");
        mal(post("/api/hucha", nuevas(nueva(cuenta, "A", "\"todaLaCuenta\":true"))), "ya tiene otra hucha");
        comprueba("1000", "700", "300");
        // Dinero que no se contaba: sube el saldo y no lo libre.
        bien(post("/api/hucha", nuevas(nueva(cuenta, "Fuera", "\"guardado\":500,\"faltaEnElSaldo\":true"))));
        comprueba("1500", "700", "300");

        long broker = crear(ana, "/api/cuenta",
                "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":5,\"tipo\":\"INVERSION\",\"plataforma\":\"BROKER\"}");
        mal(post("/api/hucha", nuevas(nueva(broker, "A", "\"guardado\":1"))), "cuentas corrientes");
        bien(enviar(ana, HttpMethod.PUT, "/api/hucha/cuenta/" + otra, "{\"paraHuchas\":false}"));
        mal(post("/api/hucha", nuevas(nueva(otra, "A", "\"guardado\":1"))), "no se usa para huchas");
        mal(enviar(ana, HttpMethod.PUT, "/api/hucha/cuenta/" + cuenta, "{\"paraHuchas\":false}"), "archívalas antes");
    }

    @Test
    void unaHuchaConTodaLaCuentaSubeYBajaConElla() throws Exception {
        bien(post("/api/hucha", nuevas(nueva(otra, "Colchón", "\"todaLaCuenta\":true"))));
        long colchon = id("Colchón");
        crear(ana, "/api/cuenta/" + otra + "/transacciones", gasto("20", null));
        assertThat(dato(colchon, "disponible")).isEqualByComparingTo("30");
        assertThat(new BigDecimal(get(ana, "/api/hucha/" + colchon + "/actividad").dato("$.saldoInicial").toString()))
                .isEqualByComparingTo("50");
        mal(asignar(null, colchon, "1"), "usa todo el saldo");
        mal(post("/api/hucha", nuevas(nueva(otra, "Más", "\"guardado\":1"))), "ya está en otra hucha");
        bien(post("/api/hucha/" + colchon + "/archivo", null));
        bien(post("/api/hucha", nuevas(nueva(otra, "Más", "\"guardado\":1"))));
        mal(enviar(ana, HttpMethod.DELETE, "/api/hucha/" + colchon + "/archivo", null), "ya tiene otra hucha");
    }

    @Test
    void archivarBorrarYOrdenar() throws Exception {
        crear(ana, "/api/cuenta/" + cuenta + "/transacciones", gasto("100", viaje));
        mal(post("/api/cuenta/" + cuenta + "/cierre", "{\"cuentaDestinoId\":" + otra + "}"), "tiene huchas");
        bien(enviar(ana, HttpMethod.PUT, "/api/hucha/orden", "{\"ids\":[%d,%d]}".formatted(regalos, viaje)));
        assertThat(get(ana, "/api/hucha").<List<String>>dato("$.huchas[*].nombre")).containsExactly("Regalos", "Viaje");
        mal(enviar(ana, HttpMethod.PUT, "/api/hucha/orden", "{\"ids\":[%d]}".formatted(viaje)), "han cambiado");

        bien(post("/api/hucha/" + viaje + "/archivo", null));
        comprueba("900", "900", "0");
        mal(asignar(null, viaje, "1"), "archivada");
        bien(enviar(ana, HttpMethod.DELETE, "/api/hucha/" + viaje + "/archivo", null));
        bien(asignar(null, viaje, "10"));
        comprueba("900", "890", "10");

        bien(enviar(ana, HttpMethod.DELETE, "/api/hucha/" + viaje, null));
        List<Object> libre = get(ana, "/api/hucha").dato("$.cuentas[?(@.id==" + cuenta + ")].libre");
        assertThat(new BigDecimal(libre.get(0).toString())).isEqualByComparingTo("900");
        assertThat(get(ana, "/api/transacciones").<Integer>dato("$.totalElementos")).isEqualTo(1);

        bien(post("/api/hucha", nuevas(nueva(otra, "Coche", "\"guardado\":10"))));
        mal(enviar(ana, HttpMethod.DELETE, "/api/cuenta/" + otra, null), "tiene huchas");
        bien(post("/api/hucha/" + id("Coche") + "/archivo", null));
        bien(enviar(ana, HttpMethod.DELETE, "/api/cuenta/" + otra, null));
    }
}
