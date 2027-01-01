package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class TrofeosTest extends ApiTestBase {

    private final YearMonth este = YearMonth.now();
    private Sesion ana;
    private long cuenta, broker, comida, sueldo;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
    }

    private void cuentas() throws Exception {
        cuenta = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Banco\",\"saldoInicial\":1000}");
        broker = crear(ana, "/api/cuenta",
                "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":90000,\"tipo\":\"INVERSION\",\"plataforma\":\"BROKER\"}");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        sueldo = crear(ana, "/api/categoria", "{\"nombre\":\"Sueldo\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"ACTIVO\"}");
    }

    private void mover(String tipo, long categoria, int importe, LocalDate fecha) throws Exception {
        crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"%s","categoriaId":%d,"importe":%d,"descripcion":"x","fecha":"%s"}"""
                .formatted(tipo, categoria, importe, fecha));
    }

    private void unAnoAhorrando() throws Exception {
        cuentas();
        for (int i = 12; i >= 1; i--) {
            mover("INGRESO", sueldo, 2000, este.minusMonths(i).atDay(1));
            mover("GASTO", comida, 1000, este.minusMonths(i).atDay(5));
            Respuesta r = enviar(ana, HttpMethod.POST, "/api/cuenta/" + cuenta + "/transacciones", """
                    {"tipoMovimiento":"TRANSFERENCIA","cuentaDestinoId":%d,"importe":300,"fecha":"%s"}"""
                    .formatted(broker, este.minusMonths(i).atDay(6)));
            assertThat(r.estado()).as(r.cuerpo()).isBetween(200, 204);
        }
    }

    private Respuesta trofeos() throws Exception {
        Respuesta r = get(ana, "/api/trofeos");
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        return r;
    }

    private static Object de(Respuesta r, String codigo, String campo) {
        return r.<List<Object>>dato("$.pistas[*].trofeos[?(@.codigo=='" + codigo + "')]." + campo).get(0);
    }

    private static double actual(Respuesta r, String pista) {
        return ((Number) r.<List<Object>>dato("$.pistas[?(@.codigo=='" + pista + "')].actual").get(0)).doubleValue();
    }

    private void vistos(String codigos, int nivel) throws Exception {
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/trofeos/vistos",
                "{\"trofeos\":[" + codigos + "],\"nivel\":" + nivel + "}");
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(204);
    }

    @Test
    void unUsuarioNuevoNoTieneNadaYElPrimeroLeAvisaComoUnoNormal() throws Exception {
        Respuesta r = trofeos();
        assertThat(r.<Integer>dato("$.conseguidos")).isZero();
        assertThat(r.<Integer>dato("$.total")).isEqualTo(44);
        assertThat(r.<Boolean>dato("$.avisos.primeraVez")).isFalse();
        cuentas();
        r = trofeos();
        assertThat(r.<List<String>>dato("$.avisos.trofeos")).containsExactly("PASOS_CUENTA");
        assertThat(r.<Boolean>dato("$.avisos.primeraVez")).isFalse();
    }

    @Test
    void elHistorialCuentaConSuFechaYElAvisoSoloSaleHastaQueSeVe() throws Exception {
        unAnoAhorrando();
        Respuesta r = trofeos();
        String cierre = este.minusMonths(1).atEndOfMonth().toString();
        assertThat(de(r, "TASA_AHORRO_20", "fecha")).isEqualTo(cierre);
        assertThat(de(r, "MESES_AHORRANDO_12", "fecha")).isEqualTo(cierre);
        assertThat(de(r, "MESES_AHORRANDO_3", "fecha")).isEqualTo(este.minusMonths(10).atEndOfMonth().toString());
        assertThat(actual(r, "TASA_AHORRO")).isEqualTo(50);
        assertThat(actual(r, "INVERSIONES")).isEqualTo(15);
        // Una transferencia son dos filas, pero un movimiento.
        assertThat(actual(r, "MOVIMIENTOS")).isEqualTo(36);
        // 1.000 + 12 × (2.000 − 1.000 − 300): lo del broker no cuenta.
        assertThat(actual(r, "COLCHON")).isEqualTo(9.4);
        assertThat(r.<Boolean>dato("$.avisos.primeraVez")).isTrue();
        int nivel = r.dato("$.rango.nivel");
        assertThat(r.<Integer>dato("$.avisos.nivelAntes")).isEqualTo(1);
        assertThat(r.<Integer>dato("$.avisos.nivelAhora")).isEqualTo(nivel).isGreaterThan(3);
        assertThat(get(ana, "/api/rango").<Integer>dato("$.nivel")).isEqualTo(nivel);

        List<String> codigos = r.dato("$.avisos.trofeos");
        assertThat(trofeos().<List<String>>dato("$.avisos.trofeos")).isEqualTo(codigos);
        vistos("\"" + String.join("\",\"", codigos) + "\"", nivel);
        r = trofeos();
        assertThat(r.<List<String>>dato("$.avisos.trofeos")).isEmpty();
        assertThat(r.<Boolean>dato("$.avisos.primeraVez")).isFalse();
        assertThat(r.<Integer>dato("$.avisos.nivelAntes")).isEqualTo(nivel);
    }

    @Test
    void noSeDaPorVistoUnRangoQueNoSeHaTenido() throws Exception {
        cuentas();
        trofeos();
        vistos("", 10);
        assertThat(trofeos().<Integer>dato("$.avisos.nivelAntes")).isEqualTo(1);
        assertThat(enviar(ana, HttpMethod.POST, "/api/trofeos/vistos", "{\"trofeos\":[],\"nivel\":11}").estado())
                .isEqualTo(400);
    }

    @Test
    void borrarLosDatosNoQuitaUnoParaSiempre() throws Exception {
        cuentas();
        long id = crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"GASTO","categoriaId":%d,"importe":5,"descripcion":"x","fecha":"2026-03-02"}"""
                .formatted(comida));
        assertThat(de(trofeos(), "MOVIMIENTOS_1", "fecha")).isEqualTo("2026-03-02");
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/cuenta/" + cuenta + "/transacciones/" + id, null).estado())
                .isBetween(200, 204);
        Respuesta r = trofeos();
        assertThat(actual(r, "MOVIMIENTOS")).isZero();
        assertThat(de(r, "MOVIMIENTOS_1", "fecha")).isEqualTo("2026-03-02");
        assertThat(de(r, "MOVIMIENTOS_1", "estado")).isEqualTo("CONSEGUIDO");
    }

    @Test
    void unMovimientoFuturoNoCuenta() throws Exception {
        cuentas();
        mover("GASTO", comida, 5, LocalDate.now().plusDays(40));
        assertThat(actual(trofeos(), "MOVIMIENTOS")).isZero();
    }

    @Test
    void variosNavegadoresALaVezNoFallan() throws Exception {
        cuentas();
        mover("INGRESO", sueldo, 2000, este.minusMonths(1).atDay(1));
        try (ExecutorService hilos = Executors.newFixedThreadPool(8)) {
            List<Callable<Respuesta>> peticiones = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                peticiones.add(() -> get(ana, "/api/trofeos"));
            }
            for (Future<Respuesta> f : hilos.invokeAll(peticiones)) {
                assertThat(f.get().estado()).as(f.get().cuerpo()).isEqualTo(200);
            }
        }
    }

    @Test
    void cadaUnoVeSoloLosSuyos() throws Exception {
        unAnoAhorrando();
        trofeos();
        ana = registrar("otra");
        assertThat(trofeos().<Integer>dato("$.conseguidos")).isZero();
        assertThat(enviar(null, HttpMethod.GET, "/api/trofeos", null).estado()).isIn(401, 403);
    }

    @Test
    void deudasHuchasInversionesYPrimerosPasosSalenDeSusDatos() throws Exception {
        cuentas();
        long deuda = crear(ana, "/api/deuda", """
                {"nombreDeuda":"Coche","importe":1000,"acreedor":"Banco","frecuencia":"MENSUAL","cuota":100,
                 "fechaVencimiento":"2090-01-01"}""");
        Respuesta p = enviar(ana, HttpMethod.POST, "/api/deuda/" + deuda + "/pago",
                "{\"cuentaId\":%d,\"categoriaId\":%d,\"importe\":600,\"fecha\":\"%s\"}"
                        .formatted(cuenta, comida, LocalDate.now()));
        assertThat(p.estado()).as(p.cuerpo()).isBetween(200, 204);
        crear(ana, "/api/recurrente", """
                {"nombre":"Luz","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                 "fechaPrimerPago":"2026-01-01","importeInicial":50}""".formatted(comida));
        crear(ana, "/api/presupuesto", """
                {"nombre":"Enero","periodo":"MENSUAL","anio":2026,"mes":1,"cantidadBase":300,
                 "descontarGastosFijos":false,"partidas":[{"categoriaId":%d,"importe":100}]}""".formatted(comida));
        for (String nombre : List.of("Fondos", "Oro", "Bolsa")) {
            long categoria = crear(ana, "/api/categoria", "{\"nombre\":\"" + nombre + "\",\"tipo\":\"INVERSION\"}");
            crear(ana, "/api/inversion", """
                    {"categoriaId":%d,"nombre":"%s","capitalAportado":100,"capitalTotal":120,"cuentaId":%d}"""
                    .formatted(categoria, nombre, broker));
        }
        Respuesta h = enviar(ana, HttpMethod.POST, "/api/hucha", """
                {"huchas":[{"cuentaId":%d,"nombre":"Viaje","imagen":"avion","meta":300,"guardado":300,"bajaAlGastar":true,"faltaEnElSaldo":false,"todaLaCuenta":false},
                           {"cuentaId":%d,"nombre":"Moto","imagen":"avion","meta":900,"guardado":10,"bajaAlGastar":true,"faltaEnElSaldo":false,"todaLaCuenta":false}]}"""
                .formatted(cuenta, cuenta));
        assertThat(h.estado()).as(h.cuerpo()).isBetween(200, 204);
        Respuesta r = trofeos();
        assertThat(actual(r, "DEUDAS")).isEqualTo(60);
        assertThat(de(r, "DEUDAS_50", "fecha")).isEqualTo(LocalDate.now().toString());
        assertThat(de(r, "DEUDAS_75", "fecha")).isNull();
        assertThat(actual(r, "HUCHAS")).isEqualTo(1);
        assertThat(actual(r, "DIVERSIFICACION")).isEqualTo(3);
        for (String c : List.of("PASOS_CUENTA", "PASOS_RECURRENTE", "PASOS_PRESUPUESTO", "INVERSIONES_PRIMERA",
                "DIVERSIFICACION_3", "HUCHAS_PRIMERA", "HUCHAS_1")) {
            assertThat(de(r, c, "fecha")).as(c).isEqualTo(LocalDate.now().toString());
        }
    }
}
