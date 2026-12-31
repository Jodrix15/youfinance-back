package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cantidad, precio y variación de las posiciones, con la base de datos de verdad. */
class InversionesTest extends ApiTestBase {

    private static final LocalDate HOY = LocalDate.now();

    @Autowired
    JdbcTemplate sql;

    private Sesion ana;
    private long fondos, broker, otro;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        fondos = crear(ana, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        broker = cuenta("Broker", 1000);
        otro = cuenta("Otro", 0);
    }

    @Test
    void altaCompraYVentaCuadranConElEfectivo() throws Exception {
        long id = conCantidad(broker, "10", "15");
        cifras(id, "10", "15", "150.00", "100");
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":2.5,\"precio\":16.01}", 200);
        cifras(id, "12.5", "15", "187.50", "140.03");
        assertThat(efectivo(broker)).isEqualByComparingTo("959.97");
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":12.6,\"precio\":16}", 400);
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":5,\"precio\":16}", 200);
        cifras(id, "7.5", "15", "112.50", "84.02");
        assertThat(efectivo(broker)).isEqualByComparingTo("1039.97");
        assertThat(cifra("/api/inversion/resumen", "$.importeTotal")).isEqualByComparingTo("112.5");
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":7.5,\"precio\":16}", 204);
        assertThat(get(ana, "/api/inversion/" + id).estado()).isEqualTo(404);
        assertThat(efectivo(broker)).isEqualByComparingTo("1159.97");
    }

    @Test
    void laQueNoTieneCantidadSigueComoAntes() throws Exception {
        long id = crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":100,"capitalTotal":120.55,"cuentaId":%d}"""
                .formatted(fondos, broker));
        Respuesta r = get(ana, "/api/inversion/" + id);
        assertThat(r.<Object>dato("$.cantidad")).isNull();
        assertThat(r.<Boolean>dato("$.noCotiza")).isFalse();
        editar(id, "{\"valorActual\":130}", 200);
        assertThat(cifra("/api/inversion/" + id, "$.capitalTotal")).isEqualByComparingTo("130");
        editar(id, "{\"cantidad\":3}", 400);
        editar(id, "{\"codigo\":\" ie00ejemplo1 \",\"cantidad\":3,\"precio\":43.21}", 200);
        cifras(id, "3", "43.21", "129.63", "100");
        assertThat(get(ana, "/api/inversion/" + id).<String>dato("$.codigo")).isEqualTo("IE00EJEMPLO1");
        editar(id, "{\"valorActual\":1}", 400);
        editar(id, "{\"valorActual\":125,\"noCotiza\":true}", 200);
        r = get(ana, "/api/inversion/" + id);
        assertThat(r.<Object>dato("$.precio")).isNull();
        assertThat(r.<Boolean>dato("$.noCotiza")).isTrue();
        assertThat(sql.queryForObject("select count(*) from inversion_precio where inversion_id = ?", Integer.class, id)).isZero();
        editar(id, "{}", 400);
    }

    @Test
    void laVariacionSaleDeLosPreciosYNoDeLoComprado() throws Exception {
        long id = conCantidad(broker, "10", "15");
        long otra = conCantidad(otro, "4", "50");
        // Con un solo precio no se sabe la variación.
        assertThat(get(ana, "/api/inversion/variaciones").<List<?>>dato("$.posiciones")).isEmpty();
        assertThat(get(ana, "/api/inversion/variaciones").<Object>dato("$.total")).isNull();

        precio(id, HOY.minusMonths(7), "10");
        precio(otra, HOY.minusDays(20), "40");
        Respuesta r = get(ana, "/api/inversion/variaciones?rango=M3");
        assertThat(num(r, "$.posiciones[0].porcentaje")).isEqualByComparingTo("50");
        assertThat(r.<String>dato("$.posiciones[0].desde")).isEqualTo(HOY.minusMonths(3).toString());
        assertThat(num(r, "$.posiciones[1].porcentaje")).isEqualByComparingTo("25");
        assertThat(r.<String>dato("$.posiciones[1].desde")).isEqualTo(HOY.minusDays(20).toString());
        // De 10×10 + 4×40 = 260 a 10×15 + 4×50 = 350.
        assertThat(num(r, "$.total")).isEqualByComparingTo("34.62");
        r = get(ana, "/api/inversion/variaciones?rango=M3&cuentas=" + otro);
        assertThat(num(r, "$.total")).isEqualByComparingTo("25");
        assertThat(r.<List<?>>dato("$.posiciones")).hasSize(1);

        // Comprar más al mismo precio no es una subida.
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":20,\"precio\":15}", 200);
        assertThat(num(get(ana, "/api/inversion/variaciones"), "$.posiciones[0].porcentaje")).isEqualByComparingTo("50");

        r = get(ana, "/api/inversion/" + otra + "/precios?rango=M1");
        List<Object> precios = r.dato("$.precios");
        assertThat(precios.get(0)).isNull();
        assertThat(new BigDecimal(precios.get(precios.size() - 2).toString())).isEqualByComparingTo("40");
        assertThat(new BigDecimal(precios.get(precios.size() - 1).toString())).isEqualByComparingTo("50");

        Sesion luis = registrar("luis");
        assertThat(get(luis, "/api/inversion/variaciones?cuentas=" + broker).<List<?>>dato("$.posiciones")).isEmpty();
        long suya = crear(luis, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        editar(id, "{\"categoriaId\":%d}".formatted(suya), 403);
    }

    @Test
    void unaCompraAntiguaDejaSuPrecioEnElHistorialSinCambiarElDeHoy() throws Exception {
        long id = conCantidad(broker, "10", "15");
        LocalDate dia = HOY.minusDays(10);
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":1,\"precio\":12,\"fecha\":\"%s\"}".formatted(dia), 200);
        cifras(id, "11", "15", "165.00", "112");
        assertThat(num(get(ana, "/api/inversion/variaciones"), "$.posiciones[0].porcentaje")).isEqualByComparingTo("25");
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":1,\"precio\":12,\"fecha\":\"%s\"}".formatted(HOY.plusDays(2)), 400);
    }

    @Test
    void repartirPasaUnidadesYNoCambiaElTotal() throws Exception {
        long id = conCantidad(broker, "84.37", "14.22");
        precio(id, HOY.minusDays(9), "13");
        String ruta = "/api/inversion/" + id + "/reparto";
        Respuesta r = enviar(ana, HttpMethod.POST, ruta, tramos(otro, "300"));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(cifra("/api/inversion/resumen", "$.importeTotal")).isEqualByComparingTo("1199.74");
        assertThat(sql.queryForObject("select sum(cantidad) from inversion where categoria_id = ?", BigDecimal.class, fondos))
                .isEqualByComparingTo("84.37");
        // Es el mismo activo: conserva sus precios.
        assertThat(get(ana, "/api/inversion/variaciones").<List<?>>dato("$.posiciones")).hasSize(2);

        // El resto se junta con la parte que ya estaba allí y la original desaparece.
        r = enviar(ana, HttpMethod.POST, ruta, tramos(otro, "899.74"));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(get(ana, "/api/inversion").<List<?>>dato("$")).hasSize(1);
        assertThat(num(get(ana, "/api/inversion"), "$[0].cantidad")).isEqualByComparingTo("84.37");
        assertThat(num(get(ana, "/api/inversion"), "$[0].capitalTotal")).isEqualByComparingTo("1199.74");
        assertThat(num(get(ana, "/api/inversion"), "$[0].capitalAportado")).isEqualByComparingTo("100");
    }

    @Test
    void retirarVendeUnidadesYElHistorialDeLaCuentaLoSigue() throws Exception {
        long id = conCantidad(broker, "10", "15");
        long nomina = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Nómina\",\"saldoInicial\":0,\"tipo\":\"CORRIENTE\"}");
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/inversion/cuentas/" + broker + "/retirada", """
                {"inversionId":%d,"cuentaDestinoId":%d,"importe":50,"fecha":"%s"}""".formatted(id, nomina, HOY));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(204);
        cifras(id, "6.6666666667", "15", "100.00", "66.67");
        assertThat(sql.queryForObject("select valor from inversion_valor where cuenta_id = ? order by fecha desc limit 1",
                BigDecimal.class, broker)).isEqualByComparingTo("100");
    }

    @Test
    void cadaOperacionQuedaGuardadaAunqueSeVendaTodo() throws Exception {
        long id = conCantidad(broker, "10", "15");
        assertThat(operaciones(id)).isEmpty();
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":10,\"precio\":20,\"comision\":1.5,\"impuestos\":0.5}", 200);
        // 100 de antes + 200 + 2 de gastos.
        cifras(id, "20", "15", "300.00", "302");
        assertThat(efectivo(broker)).isEqualByComparingTo("798");
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":1,\"precio\":2,\"comision\":2}", 400);
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":20,\"precio\":16,\"comision\":-1}", 400);
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":20,\"precio\":16,\"comision\":3}", 204);
        assertThat(efectivo(broker)).isEqualByComparingTo("1115");

        List<Map<String, Object>> o = operaciones(id);
        assertThat(o).hasSize(2);
        assertThat(o.get(0)).containsEntry("tipo", "COMPRA").containsEntry("nombre", "Mundo")
                .containsEntry("importe", new BigDecimal("200.00")).containsEntry("comision", new BigDecimal("1.50"))
                .containsEntry("impuestos", new BigDecimal("0.50")).containsEntry("aportado_baja", null)
                .containsEntry("cuenta_id", broker);
        assertThat(o.get(1)).containsEntry("tipo", "VENTA").containsEntry("importe", new BigDecimal("320.00"))
                .containsEntry("aportado_baja", new BigDecimal("302.00"));
        assertThat(o).allSatisfy(x -> assertThat(x.get("transaccion_id")).isNotNull());

        // Cambiar el día del movimiento cambia el de la operación; borrarlo no la borra.
        long movimiento = (long) o.get(1).get("transaccion_id");
        String ruta = "/api/cuenta/" + broker + "/transacciones/" + movimiento;
        Respuesta r = enviar(ana, HttpMethod.PUT, ruta, """
                {"tipoMovimiento":"INVERSION","categoriaId":%d,"importe":317,"fecha":"%s"}"""
                .formatted(fondos, HOY.minusDays(3)));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(operaciones(id).get(1).get("fecha")).hasToString(HOY.minusDays(3).toString());
        r = enviar(ana, HttpMethod.DELETE, ruta, null);
        assertThat(r.estado()).as(r.cuerpo()).isLessThan(300);
        assertThat(operaciones(id).get(1)).containsEntry("transaccion_id", null);
    }

    @Test
    void lasAportacionesDelAltaYLasRetiradasTambienSeGuardan() throws Exception {
        long id = crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Préstamos","capitalAportado":100,"capitalTotal":120,"cuentaId":%d,"desdeEfectivo":true}"""
                .formatted(fondos, broker));
        operar(id, "{\"tipo\":\"VENTA\",\"importe\":60}", 200);
        List<Map<String, Object>> o = operaciones(id);
        assertThat(o).extracting(x -> x.get("tipo")).containsExactly("APORTACION", "RETIRADA");
        assertThat(o.get(1)).containsEntry("aportado_baja", new BigDecimal("50.00")).containsEntry("cantidad", null);
    }

    @Test
    void unDividendoPuedeSerDeUnaPosicionYNoSeOlvidaAlBorrarla() throws Exception {
        long id = conCantidad(broker, "10", "15");
        long ajena = conCantidad(otro, "1", "15");
        long dividendos = crear(ana, "/api/categoria",
                "{\"nombre\":\"Cupones\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"INVERSION\"}");
        String ruta = "/api/cuenta/" + broker + "/transacciones";
        String json = "{\"tipoMovimiento\":\"INGRESO\",\"categoriaId\":" + dividendos
                + ",\"importe\":%s,\"fecha\":\"" + HOY + "\",\"inversionId\":%s}";
        assertThat(enviar(ana, HttpMethod.POST, ruta, json.formatted("5", ajena)).estado()).isEqualTo(400);
        Respuesta r = enviar(ana, HttpMethod.POST, ruta, json.formatted("5", id));
        assertThat(r.estado()).as(r.cuerpo()).isLessThan(300);
        long movimiento = sql.queryForObject("select id from transaccion where inversion_id = ?", Long.class, id);

        assertThat(enviar(ana, HttpMethod.DELETE, "/api/inversion/" + id, null).estado()).isLessThan(300);
        // Editarlo sin decir la posición no la quita, aunque ya no exista; con 0, sí.
        r = enviar(ana, HttpMethod.PUT, ruta + "/" + movimiento, json.formatted("6", "null"));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(num(r, "$.inversionId")).isEqualByComparingTo(String.valueOf(id));
        r = enviar(ana, HttpMethod.PUT, ruta + "/" + movimiento, json.formatted("6", "0"));
        assertThat(r.<Object>dato("$.inversionId")).isNull();

        Sesion luis = registrar("luis");
        long suya = crear(luis, "/api/cuenta", "{\"nombreCuenta\":\"B\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
        long cat = crear(luis, "/api/categoria",
                "{\"nombre\":\"Cupones\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"INVERSION\"}");
        assertThat(enviar(luis, HttpMethod.POST, "/api/cuenta/" + suya + "/transacciones",
                json.replace("" + dividendos, "" + cat).formatted("5", ajena)).estado()).isEqualTo(403);
    }

    // ── Apoyo ──

    private List<Map<String, Object>> operaciones(long id) {
        return sql.queryForList("select * from inversion_operacion where inversion_id = ? order by id", id);
    }

    private long cuenta(String nombre, int saldo) throws Exception {
        return crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"%s\",\"saldoInicial\":%d,\"tipo\":\"INVERSION\"}"
                .formatted(nombre, saldo));
    }

    private long conCantidad(long cuenta, String cantidad, String precio) throws Exception {
        return crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":100,"cuentaId":%d,"cantidad":%s,"precio":%s}"""
                .formatted(fondos, cuenta, cantidad, precio));
    }

    private static String tramos(long cuenta, String importe) {
        return "{\"tramos\":[{\"cuentaId\":%d,\"importe\":%s}]}".formatted(cuenta, importe);
    }

    private void operar(long id, String json, int estado) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/inversion/" + id + "/operaciones", json);
        assertThat(r.estado()).as(json + " " + r.cuerpo()).isEqualTo(estado);
    }

    private void editar(long id, String json, int estado) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.PUT, "/api/inversion/" + id, json);
        assertThat(r.estado()).as(json + " " + r.cuerpo()).isEqualTo(estado);
    }

    private void precio(long id, LocalDate fecha, String precio) {
        sql.update("insert into inversion_precio (inversion_id, fecha, precio) values (?, ?, ?)", id, fecha, new BigDecimal(precio));
    }

    private void cifras(long id, String cantidad, String precio, String valor, String aportado) throws Exception {
        Respuesta r = get(ana, "/api/inversion/" + id);
        assertThat(num(r, "$.cantidad")).isEqualByComparingTo(cantidad);
        assertThat(num(r, "$.precio")).isEqualByComparingTo(precio);
        assertThat(num(r, "$.capitalTotal")).isEqualByComparingTo(valor);
        assertThat(num(r, "$.capitalAportado")).isEqualByComparingTo(aportado);
    }

    private BigDecimal efectivo(long cuenta) throws Exception {
        return cifra("/api/inversion/cuentas/" + cuenta, "$.efectivo");
    }

    private BigDecimal cifra(String ruta, String dato) throws Exception {
        return num(get(ana, ruta), dato);
    }

    private static BigDecimal num(Respuesta r, String dato) {
        return new BigDecimal(r.<Object>dato(dato).toString());
    }
}
