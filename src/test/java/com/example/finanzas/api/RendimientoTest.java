package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Lo que rinden las inversiones y su divisa, zona y sector, con la base de datos de verdad. */
class RendimientoTest extends ApiTestBase {

    private static final LocalDate HOY = LocalDate.now();
    private static final String RUTA = "/api/inversion/rendimiento";

    @Autowired
    JdbcTemplate sql;

    private Sesion ana;
    private String idAna;
    private long fondos, broker, otro;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        idAna = sql.queryForObject("select id from users where username = ?", String.class, ana.usuario());
        fondos = crear(ana, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        broker = cuenta("Broker", 1000);
        otro = cuenta("Otro", 0);
    }

    @Test
    void sinPosicionesNoHayNadaQueContar() throws Exception {
        Respuesta r = get(ana, RUTA);
        assertThat(r.<Object>dato("$.desde")).isNull();
        assertThat(r.<Object>dato("$.total.rentabilidad")).isNull();
        assertThat(r.<List<?>>dato("$.meses")).isEmpty();
        assertThat(get(ana, RUTA + "/evolucion").<List<?>>dato("$.fechas")).isEmpty();
    }

    @Test
    void lasDosRentabilidadesDeUnHistorialConocido() throws Exception {
        entrada(HOY.minusDays(400), 1000);
        valor(HOY.minusDays(400), 1000);
        valor(HOY.minusDays(200), 1100);
        entrada(HOY.minusDays(100), 1000);
        valor(HOY.minusDays(100), 2100);
        valor(HOY.minusDays(50), 2310);
        dividendo(HOY.minusDays(10), 10);

        Respuesta r = get(ana, RUTA);
        assertThat(r.<String>dato("$.desde")).isEqualTo(HOY.minusDays(400).toString());
        cifra(r, "$.total.ganado", "320");
        cifra(r, "$.total.cobrado", "10");
        cifra(r, "$.total.valor", "310");
        // 1,10 × 1,10 × (1 + 10/2310): la aportación de en medio no influye.
        cifra(r, "$.total.rentabilidad", "21.52");
        cifra(r, "$.total.rentabilidadAnual", "19.47");
        cifra(r, "$.total.rentabilidadDinero", "26.05");
        assertThat(suma(r, "$.anios[*].ganado")).isEqualByComparingTo("320");
        assertThat(suma(r, "$.meses[*].ganado")).isEqualByComparingTo("320");

        r = get(ana, RUTA + "/evolucion?rango=M1");
        List<Object> valores = r.dato("$.valores");
        assertThat(new BigDecimal(valores.get(0).toString())).isZero();
        assertThat(new BigDecimal(valores.get(valores.size() - 1).toString())).isEqualByComparingTo("0.43");
        cifra(r, "$.ganado", "10");

        cifra(get(ana, RUTA + "?anio=" + HOY.minusDays(400).getYear()), "$.total.cobrado", "0");
        // Con otra cuenta no hay nada, y otro usuario no ve lo de Ana.
        assertThat(get(ana, RUTA + "?cuentas=" + otro).<Object>dato("$.desde")).isNull();
        assertThat(get(registrar("luis"), RUTA + "?cuentas=" + broker).<Object>dato("$.desde")).isNull();
    }

    @Test
    void siDeAntesNoSeSabeTodoSeCuentaDesdeEseDia() throws Exception {
        sql.update("update users set rendimiento_desde = ? where id = ?", HOY.minusDays(20), idAna);
        valor(HOY.minusDays(60), 500);
        entrada(HOY.minusDays(30), 100);
        dividendo(HOY.minusDays(25), 7);
        valor(HOY.minusDays(30), 1000);
        valor(HOY.minusDays(5), 1050);
        Respuesta r = get(ana, RUTA);
        assertThat(r.<String>dato("$.desde")).isEqualTo(HOY.minusDays(20).toString());
        cifra(r, "$.total.ganado", "50");
        cifra(r, "$.total.rentabilidad", "5");
        cifra(r, "$.total.rentabilidadDinero", "5");
        // Con menos de un año no se dice nada al año.
        assertThat(r.<Object>dato("$.total.rentabilidadAnual")).isNull();
    }

    @Test
    void comprarYVenderSeparaLoGanadoDeLoQueSeMete() throws Exception {
        long id = posicion(broker, "10", "15");
        ganado("0", "");
        operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":10,\"precio\":20,\"comision\":1.5,\"impuestos\":0.5}");
        operar(id, "{\"tipo\":\"VENTA\",\"cantidad\":20,\"precio\":16,\"comision\":3}");
        Respuesta r = get(ana, RUTA);
        // De 150 + 200 + 2 de gastos a 320 - 3.
        cifra(r, "$.total.ganado", "-35");
        cifra(r, "$.total.vendido", "18");
        cifra(r, "$.total.comisiones", "-4.5");
        cifra(r, "$.total.impuestos", "-0.5");
        cifra(r, "$.total.valor", "-48");
        cifra(r, "$.meses[0].gastos", "-5");
        cifra(r, "$.total.rentabilidad", "-10");
    }

    @Test
    void loQueNoEsGanarNiPerderNoCuenta() throws Exception {
        long id = posicion(broker, "10", "15");
        editar(id, "{\"cantidad\":12}");
        ganado("0", "");
        editar(id, "{\"precio\":16}");
        ganado("12", "");
        assertThat(enviar(ana, HttpMethod.PUT, "/api/inversion/" + id + "/cuenta", "{\"cuentaId\":" + otro + "}").estado())
                .isEqualTo(200);
        ganado("0", "?cuentas=" + otro);
        ganado("12", "?cuentas=" + broker);
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/inversion/" + id + "/reparto",
                "{\"tramos\":[{\"cuentaId\":%d,\"importe\":80}]}".formatted(broker));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        ganado("0", "?cuentas=" + otro);
        ganado("12", "?cuentas=" + broker);
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/inversion/" + id, null).estado()).isLessThan(300);
        ganado("0", "?cuentas=" + otro);
        ganado("12", "");
    }

    @Test
    void unaCompraConFechaPasadaEntraEseDiaSalgaOnoDelEfectivo() throws Exception {
        for (boolean delEfectivo : new boolean[]{true, false}) {
            long id = posicion(otro, "1", "100");
            valor(otro, HOY.minusDays(30), 100);
            sql.update("update inversion_flujo set fecha = ? where cuenta_id = ?", HOY.minusDays(30), otro);
            if (delEfectivo) {
                sql.update("update cuenta set saldo_inicial = 1000 where id = ?", otro);
            }
            operar(id, "{\"tipo\":\"COMPRA\",\"cantidad\":1,\"precio\":100,\"desdeEfectivo\":%s,\"fecha\":\"%s\"}"
                    .formatted(delEfectivo, HOY.minusDays(10)));
            Respuesta r = get(ana, RUTA + "/evolucion?rango=M3&cuentas=" + otro);
            assertThat(r.<List<Object>>dato("$.valores")).as("" + delEfectivo)
                    .allSatisfy(v -> assertThat(new BigDecimal(v.toString())).isZero());
            otro = cuenta("Otra más", 0);
        }
    }

    @Test
    void divisaZonaYSectorSeGuardanEnteros() throws Exception {
        long id = posicion(broker, "10", "15");
        assertThat(get(ana, "/api/inversion/" + id).<Object>dato("$.divisa")).isNull();
        clasificar(ana, id, "{\"divisa\":\"USD\",\"zonas\":{\"EUROPA\":30.5,\"NORTEAMERICA\":60,\"EMERGENTES\":0},"
                + "\"sectores\":{\"TECNOLOGIA\":100}}", 200);
        Respuesta r = get(ana, "/api/inversion");
        assertThat(r.<String>dato("$[0].divisa")).isEqualTo("USD");
        assertThat(r.<java.util.Map<String, Object>>dato("$[0].zonas")).hasSize(2);
        cifra(r, "$[0].zonas.EUROPA", "30.5");
        clasificar(ana, id, "{\"zonas\":{\"EUROPA\":60,\"NORTEAMERICA\":50}}", 400);
        clasificar(ana, id, "{\"zonas\":{\"EUROPA\":-1}}", 400);
        clasificar(ana, id, "{\"zonas\":{\"MARTE\":10}}", 400);
        clasificar(registrar("luis"), id, "{}", 403);
        // Al repartirla entre cuentas, la parte nueva es el mismo activo.
        enviar(ana, HttpMethod.POST, "/api/inversion/" + id + "/reparto",
                "{\"tramos\":[{\"cuentaId\":%d,\"importe\":50}]}".formatted(otro));
        assertThat(get(ana, "/api/inversion").<List<Object>>dato("$[*].sectores.TECNOLOGIA")).hasSize(2);
        // Los redondeos de una ficha pueden pasarse un poco: se guarda lo escrito.
        clasificar(ana, id, "{\"zonas\":{\"EUROPA\":60.2,\"EMERGENTES\":40.1}}", 200);
        assertThat(new BigDecimal(get(ana, "/api/inversion/" + id).<Object>dato("$.zonas.EUROPA").toString())).isEqualByComparingTo("60.2");
        clasificar(ana, id, "{\"zonas\":{\"EUROPA\":100}}", 200);
        r = get(ana, "/api/inversion/" + id);
        assertThat(r.<Object>dato("$.divisa")).isNull();
        assertThat(r.<java.util.Map<String, Object>>dato("$.sectores")).isEmpty();
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/inversion/" + id, null).estado()).isLessThan(300);
        assertThat(sql.queryForObject("select count(*) from inversion_zona where inversion_id = ?", Integer.class, id)).isZero();
    }

    // ── Apoyo ──

    private void ganado(String importe, String filtro) throws Exception {
        cifra(get(ana, RUTA + filtro), "$.total.ganado", importe);
    }

    private static void cifra(Respuesta r, String dato, String esperado) {
        assertThat(new BigDecimal(r.<Object>dato(dato).toString())).as(dato).isEqualByComparingTo(esperado);
    }

    private static BigDecimal suma(Respuesta r, String dato) {
        return r.<List<Object>>dato(dato).stream().map(n -> new BigDecimal(n.toString()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void valor(LocalDate fecha, int valor) {
        valor(broker, fecha, valor);
    }

    private void valor(long cuenta, LocalDate fecha, int valor) {
        sql.update("insert into inversion_valor (user_id, cuenta_id, fecha, valor) values (?, ?, ?, ?)", idAna, cuenta, fecha, valor);
    }

    private void entrada(LocalDate fecha, int importe) {
        sql.update("insert into inversion_flujo (user_id, cuenta_id, fecha, importe) values (?, ?, ?, ?)", idAna, broker, fecha, importe);
    }

    private void dividendo(LocalDate fecha, int importe) {
        sql.update("insert into transaccion (user_id, cuenta_id, fecha_transaccion, importe, tipo_movimiento) values (?, ?, ?, ?, 'INGRESO')",
                idAna, broker, fecha, importe);
    }

    private long cuenta(String nombre, int saldo) throws Exception {
        return crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"%s\",\"saldoInicial\":%d,\"tipo\":\"INVERSION\"}".formatted(nombre, saldo));
    }

    private long posicion(long cuenta, String cantidad, String precio) throws Exception {
        return crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":100,"cuentaId":%d,"cantidad":%s,"precio":%s}"""
                .formatted(fondos, cuenta, cantidad, precio));
    }

    private void operar(long id, String json) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/inversion/" + id + "/operaciones", json);
        assertThat(r.estado()).as(json + " " + r.cuerpo()).isBetween(200, 204);
    }

    private void editar(long id, String json) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.PUT, "/api/inversion/" + id, json);
        assertThat(r.estado()).as(json + " " + r.cuerpo()).isEqualTo(200);
    }

    private void clasificar(Sesion quien, long id, String json, int estado) throws Exception {
        Respuesta r = enviar(quien, HttpMethod.PUT, "/api/inversion/" + id + "/clasificacion", json);
        assertThat(r.estado()).as(json + " " + r.cuerpo()).isEqualTo(estado);
    }
}
