package com.example.finanzas.api;

import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.UserRepository;
import com.example.finanzas.service.impl.EodhdPrecios;
import com.example.finanzas.service.impl.HistorialInversiones;
import com.example.finanzas.service.impl.HistorialPrecios;
import com.example.finanzas.service.impl.PreciosAutomaticos;
import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse;
import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse.Motivo;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Precios automáticos contra un proveedor de mentira, con la forma de respuesta que documenta EODHD. */
class PreciosAutomaticosTest extends ApiTestBase {

    private static final LocalDate HOY = LocalDate.now();
    private static final LocalDate CIERRE = HOY.minusDays(1);
    private static final String UNO = "IE00B4L5Y983", DOS = "US0378331005";

    @Autowired JdbcTemplate sql;
    @Autowired InversionRepository inversiones;
    @Autowired UserRepository usuarios;
    @Autowired HistorialPrecios precios;
    @Autowired HistorialInversiones historial;
    @Autowired TransactionTemplate transaccion;

    private HttpServer servidor;
    private final Map<String, String> respuestas = new HashMap<>();
    private final List<String> pedidos = new ArrayList<>();
    private int estado = 200;
    private Sesion ana;
    private long fondos, broker;

    @BeforeEach
    void datos() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/api/search/", x -> {
            String isin = x.getRequestURI().getPath().substring("/api/search/".length());
            pedidos.add(isin);
            byte[] cuerpo = respuestas.getOrDefault(isin, "[]").getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, cuerpo.length);
            x.getResponseBody().write(cuerpo);
            x.close();
        });
        servidor.start();
        ana = registrar("ana");
        fondos = crear(ana, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        broker = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    @Test
    void poneElCierreEnEurosYRevalora() throws Exception {
        long id = posicion(UNO, HOY.minusDays(9));
        respuestas.put(UNO, "[" + mercado("US", "USD", UNO, true, "11", CIERRE) + ","
                + mercado("AS", "EUR", UNO, false, "10.5", CIERRE) + ","
                + mercado("XETRA", "EUR", UNO, false, "10.4", CIERRE.minusDays(1)) + "]");
        PreciosAutomaticos servicio = servicio(ana.usuario(), 20);
        PreciosAutomaticosResponse r = actualizar(servicio, ana);
        assertThat(r.activo()).isTrue();
        assertThat(r.actualizadas()).isEqualTo(1);
        assertThat(r.sinPrecio()).isEmpty();
        Respuesta p = get(ana, "/api/inversion/" + id);
        assertThat(new BigDecimal(p.<Object>dato("$.capitalTotal").toString())).isEqualByComparingTo("105");
        assertThat(p.<String>dato("$.precioFecha")).isEqualTo(CIERRE.toString());
        // La subida es ganancia, no dinero que entra.
        assertThat(sql.queryForObject("select count(*) from inversion_flujo where cuenta_id = ?", Integer.class, broker)).isEqualTo(1);
        // El mismo día no se vuelve a preguntar.
        assertThat(actualizar(servicio, ana).actualizadas()).isZero();
        assertThat(pedidos).containsExactly(UNO);
    }

    @Test
    void noPisaUnPrecioAManoDeHoyNiGastaUnaConsulta() throws Exception {
        posicion(UNO, HOY);
        assertThat(actualizar(servicio(ana.usuario(), 20), ana).actualizadas()).isZero();
        assertThat(pedidos).isEmpty();
    }

    @Test
    void diceCualesSeQuedanAManoYPorQue() throws Exception {
        long sinIsin = posicion("BTC", HOY.minusDays(9));
        long enDolares = posicion(DOS, HOY.minusDays(8));
        long distinto = posicion(UNO, HOY.minusDays(7));
        long desconocido = posicion("LU0000000001", HOY.minusDays(6));
        respuestas.put(DOS, "[" + mercado("US", "USD", DOS, true, "10", CIERRE) + "]");
        respuestas.put(UNO, "[" + mercado("AS", "EUR", UNO, true, "100", CIERRE) + "]");
        // El buscador también devuelve parecidos: otro ISIN no vale.
        respuestas.put("LU0000000001", "[" + mercado("AS", "EUR", UNO, true, "10", CIERRE) + "]");
        PreciosAutomaticosResponse r = actualizar(servicio(ana.usuario(), 20), ana);
        assertThat(r.actualizadas()).isZero();
        assertThat(r.sinPrecio()).extracting("inversionId", "motivo").containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(sinIsin, Motivo.SIN_ISIN),
                org.assertj.core.groups.Tuple.tuple(enDolares, Motivo.OTRA_DIVISA),
                org.assertj.core.groups.Tuple.tuple(distinto, Motivo.MUY_DISTINTO),
                org.assertj.core.groups.Tuple.tuple(desconocido, Motivo.NO_ENCONTRADO));
    }

    @Test
    void respetaElLimiteDelDiaEmpezandoPorLosMasAntiguos() throws Exception {
        posicion(UNO, HOY.minusDays(7));
        posicion(DOS, HOY.minusDays(9));
        PreciosAutomaticos servicio = servicio(ana.usuario(), 1);
        assertThat(actualizar(servicio, ana).disponible()).isFalse();
        actualizar(servicio, ana);
        assertThat(pedidos).containsExactly(DOS);
    }

    @Test
    void siElProveedorFallaParaYNoInsiste() throws Exception {
        posicion(UNO, HOY.minusDays(7));
        posicion(DOS, HOY.minusDays(9));
        estado = 402;
        PreciosAutomaticos servicio = servicio(ana.usuario(), 20);
        assertThat(actualizar(servicio, ana).disponible()).isFalse();
        actualizar(servicio, ana);
        assertThat(pedidos).hasSize(1);
    }

    @Test
    void soloParaElUsuarioElegidoYSinConfigurarNoHaceNada() throws Exception {
        posicion(UNO, HOY.minusDays(9));
        assertThat(actualizar(servicio("otra-persona", 20), ana).activo()).isFalse();
        assertThat(actualizar(servicio("", 20), ana).activo()).isFalse();
        assertThat(pedidos).isEmpty();
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/inversion/precios-automaticos", null);
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(r.<Boolean>dato("$.activo")).isFalse();
    }

    // ── Apoyo ──

    private PreciosAutomaticos servicio(String usuario, int limite) {
        EodhdPrecios proveedor = new EodhdPrecios("clave-de-prueba", "http://127.0.0.1:" + servidor.getAddress().getPort());
        return new PreciosAutomaticos(proveedor, inversiones, precios, historial, transaccion, usuario, limite);
    }

    private PreciosAutomaticosResponse actualizar(PreciosAutomaticos servicio, Sesion sesion) {
        return servicio.actualizar(usuarios.findByUsername(sesion.usuario()).orElseThrow());
    }

    private long posicion(String codigo, LocalDate precioFecha) throws Exception {
        long id = crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"P %s","capitalAportado":100,"cuentaId":%d,"cantidad":10,"precio":10,"codigo":"%s"}"""
                .formatted(fondos, codigo, broker, codigo));
        sql.update("update inversion set precio_fecha = ? where id = ?", precioFecha, id);
        return id;
    }

    private static String mercado(String mercado, String divisa, String isin, boolean principal, String cierre, LocalDate fecha) {
        return """
                {"Code":"X","Exchange":"%s","Name":"Ejemplo","Type":"ETF","Country":"X","Currency":"%s","ISIN":"%s","previousClose":%s,"previousCloseDate":"%s","isPrimary":%s}"""
                .formatted(mercado, divisa, isin, cierre, fecha, principal);
    }
}
