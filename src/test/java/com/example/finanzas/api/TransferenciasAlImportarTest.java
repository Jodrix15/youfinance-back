package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Importar en varias cuentas a la vez, sin contar dos veces una transferencia ni dejar nada a medias. */
class TransferenciasAlImportarTest extends ApiTestBase {

    private Sesion ana;
    private long a;
    private long b;
    private long comida;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        a = cuenta(ana, "A");
        b = cuenta(ana, "B");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
    }

    private long cuenta(Sesion s, String nombre) throws Exception {
        return crear(s, "/api/cuenta", "{\"nombreCuenta\":\"" + nombre + "\",\"saldoInicial\":1000}");
    }

    private Respuesta leer(Sesion s, long cuenta, String... lineas) throws Exception {
        Respuesta r = enviar(s, multipart("/api/cuenta/" + cuenta + "/importacion/lectura").file(new MockMultipartFile(
                "archivo", "m.csv", "text/csv", ("Fecha;Concepto;Importe\n" + String.join("\n", lineas)).getBytes(StandardCharsets.UTF_8))));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        return r;
    }

    private Respuesta importar(long cuenta, String fecha, String texto, String importe, String mas) throws Exception {
        return enviar(ana, HttpMethod.POST, "/api/cuenta/" + cuenta + "/importacion",
                "{\"movimientos\":[{\"fecha\":\"%s\",\"descripcion\":\"%s\",\"importe\":%s,%s}]}".formatted(fecha, texto, importe, mas));
    }

    private void bien(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo()).isLessThan(300);
    }

    private void saldos(String deA, String deB) throws Exception {
        assertThat(new BigDecimal(get(ana, "/api/cuenta/" + a).dato("$.saldo").toString())).isEqualByComparingTo(deA);
        assertThat(new BigDecimal(get(ana, "/api/cuenta/" + b).dato("$.saldo").toString())).isEqualByComparingTo(deB);
    }

    private static int parejas(Respuesta r, int linea) {
        return r.<List<Object>>dato("$.movimientos[" + linea + "].parejas").size();
    }

    @Test
    void leerNoGuardaNadaYLoImportadoConstaEnLasDosCuentas() throws Exception {
        leer(ana, a, "05/01/2026;Para mí;-200");
        // La otra mitad está solo en otro archivo: esa la empareja el front.
        assertThat(parejas(leer(ana, b, "07/01/2026;De mí;200"), 0)).isZero();
        saldos("1000", "1000");
        bien(importar(a, "2026-01-05", "Para mí", "-200", "\"otraCuentaId\":" + b));
        saldos("800", "1200");
        assertThat(leer(ana, b, "07/01/2026;De mí;200").<Boolean>dato("$.movimientos[0].posibleRepetido")).isTrue();
    }

    private Respuesta importarVarias(String cuentas) throws Exception {
        return enviar(ana, HttpMethod.POST, "/api/importacion", "{\"cuentas\":[" + cuentas + "]}");
    }

    private String cuentaJson(long cuenta, String huchas, String... lineas) {
        return "{\"cuentaId\":%d,\"huchasNuevas\":[%s],\"movimientos\":[%s]}".formatted(cuenta, huchas, String.join(",", lineas));
    }

    private static String linea(String importe, String mas) {
        return "{\"fecha\":\"2026-01-05\",\"importe\":%s,%s}".formatted(importe, mas);
    }

    private int huchas() throws Exception {
        return get(ana, "/api/hucha").<List<Object>>dato("$.huchas").size();
    }

    @Test
    void variasCuentasConHuchasNuevasEntranDeUnaVez() throws Exception {
        String viaje = "{\"nombre\":\"Viaje\",\"guardado\":300}";
        Respuesta r = importarVarias(cuentaJson(a, viaje, linea("-20", "\"huchaNueva\":\"Viaje\""), linea("-100", "\"otraCuentaId\":" + b))
                + "," + cuentaJson(b, "{\"nombre\":\"Viaje\"}", linea("-7", "\"huchaNueva\":\"Viaje\""), linea("-5", "\"categoriaId\":" + comida)));
        bien(r);
        assertThat(r.<Integer>dato("$.importados")).isEqualTo(4);
        saldos("900", "1095");
        Respuesta resumen = get(ana, "/api/hucha");
        assertThat(resumen.<List<Object>>dato("$.huchas[?(@.cuentaId==" + a + ")].disponible").toString()).isEqualTo("[320.0]");
        assertThat(resumen.<List<Object>>dato("$.huchas[?(@.cuentaId==" + b + ")].disponible").toString()).isEqualTo("[7.0]");
    }

    @Test
    void siAlgoFallaNoQuedaNiLaHucha() throws Exception {
        String viaje = "{\"nombre\":\"Viaje\",\"guardado\":300}";
        String buena = linea("-20", "\"huchaNueva\":\"Viaje\"");
        // Falla la segunda cuenta, la hucha no se ha pedido, ya hay otra cosa elegida, o no hay tanto libre.
        for (String mala : List.of(
                cuentaJson(a, viaje, buena) + "," + cuentaJson(b, "", linea("5", "\"categoriaId\":" + comida)),
                cuentaJson(a, viaje, buena, linea("-1", "\"huchaNueva\":\"Otra\"")),
                cuentaJson(a, viaje, linea("-20", "\"huchaNueva\":\"Viaje\",\"categoriaId\":" + comida)),
                cuentaJson(a, viaje.replace("300", "1001"), buena))) {
            assertThat(importarVarias(mala).estado()).as(mala).isIn(400, 409);
        }
        assertThat(huchas()).isZero();
        saldos("1000", "1000");
    }

    @Test
    void noSeImportaEnLaCuentaDeOtro() throws Exception {
        long suya = cuenta(registrar("luis"), "Suya");
        String gasto = linea("-5", "\"categoriaId\":" + comida);
        assertThat(importarVarias(cuentaJson(a, "", gasto) + "," + cuentaJson(suya, "", gasto)).estado()).isIn(403, 404);
        assertThat(importarVarias(cuentaJson(suya, "{\"nombre\":\"X\"}", linea("-5", "\"huchaNueva\":\"X\""))).estado()).isIn(403, 404);
        saldos("1000", "1000");
    }

    @Test
    void siEstabaComoGastoPasaASerTransferencia() throws Exception {
        bien(importar(a, "2026-01-05", "Para mi", "-200", "\"categoriaId\":" + comida));
        saldos("800", "1000");
        Respuesta r = leer(ana, b, "06/01/2026;De mi;200");
        assertThat(parejas(r, 0)).isEqualTo(1);
        assertThat(r.<String>dato("$.movimientos[0].parejas[0].categoria")).isEqualTo("Comida");
        int gasto = r.dato("$.movimientos[0].parejas[0].movimientoId");

        String pareja = "\"otraCuentaId\":%d,\"parejaId\":%d";
        // Ni con otro importe, ni con otra cuenta, ni otro día: no se borra nada.
        long c = cuenta(ana, "C");
        assertThat(importar(b, "2026-01-06", "x", "201", pareja.formatted(a, gasto)).estado()).isEqualTo(400);
        assertThat(importar(b, "2026-01-06", "x", "200", pareja.formatted(c, gasto)).estado()).isEqualTo(400);
        assertThat(importar(b, "2026-01-20", "x", "200", pareja.formatted(a, gasto)).estado()).isEqualTo(400);
        saldos("800", "1000");

        bien(importar(b, "2026-01-06", "De mi", "200", pareja.formatted(a, gasto)));
        saldos("800", "1200");
        assertThat(get(ana, "/api/transacciones?tipo=GASTO").<Integer>dato("$.totalElementos")).isZero();
        assertThat(get(ana, "/api/transacciones?tipo=TRANSFERENCIA").<Integer>dato("$.totalElementos")).isEqualTo(1);
    }

    @Test
    void recuerdaElTextoEnEsaCuentaHastaOlvidarlo() throws Exception {
        bien(importar(a, "2026-01-05", "PARA  Mí", "-20", "\"recordar\":true,\"otraCuentaId\":" + b));
        Respuesta r = leer(ana, a, "05/02/2026;Para mi;-30", "05/02/2026;Para mi casa;-30");
        assertThat(r.<Integer>dato("$.movimientos[0].recordada.cuentaId")).isEqualTo((int) b);
        assertThat(r.<Object>dato("$.movimientos[1].recordada")).isNull();
        assertThat(leer(ana, b, "05/03/2026;Para mi;-30").<Object>dato("$.movimientos[0].recordada")).isNull();

        // Con otra cuenta, sustituye a la anterior.
        long c = cuenta(ana, "C");
        bien(importar(a, "2026-01-06", "Para mí", "-20", "\"recordar\":true,\"otraCuentaId\":" + c));
        r = leer(ana, a, "05/02/2026;Para mi;-30");
        assertThat(r.<Integer>dato("$.movimientos[0].recordada.cuentaId")).isEqualTo((int) c);

        int id = r.dato("$.movimientos[0].recordada.id");
        bien(enviar(ana, HttpMethod.DELETE, "/api/cuenta/" + a + "/importacion/recordadas/" + id, null));
        assertThat(leer(ana, a, "05/02/2026;Para mi;-30").<Object>dato("$.movimientos[0].recordada")).isNull();
    }

    @Test
    void nadaPasaDeUnUsuarioAOtro() throws Exception {
        Sesion luis = registrar("luis");
        long suya = cuenta(luis, "Suya");
        long gasto = crear(luis, "/api/cuenta/" + suya + "/transacciones",
                "{\"tipoMovimiento\":\"GASTO\",\"categoriaId\":%d,\"importe\":70,\"descripcion\":\"x\",\"fecha\":\"2026-01-05\"}"
                        .formatted(crear(luis, "/api/categoria", "{\"nombre\":\"X\",\"tipo\":\"GASTO\"}")));
        Respuesta r = leer(ana, a, "05/01/2026;Mío;70");
        assertThat(parejas(r, 0)).isZero();
        assertThat(importar(a, "2026-01-05", "x", "70", "\"otraCuentaId\":%d,\"parejaId\":%d".formatted(b, gasto)).estado()).isEqualTo(400);
        assertThat(get(luis, "/api/transacciones?tipo=GASTO").<Integer>dato("$.totalElementos")).isEqualTo(1);
    }
}
