package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Importar guarda en bloque, con otra vía que el alta normal: se comprueba contra MySQL. */
class ImportacionApiTest extends ApiTestBase {

    @Autowired
    JdbcTemplate jdbc;

    private Sesion ana;
    private long corriente;
    private long ahorro;
    private long comida;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        corriente = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Corriente\",\"saldoInicial\":1000}");
        ahorro = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Ahorro\",\"saldoInicial\":0}");
        comida = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
    }

    private Respuesta importar(String lineas) throws Exception {
        return enviar(ana, HttpMethod.POST, "/api/cuenta/" + corriente + "/importacion",
                "{\"movimientos\":[" + lineas + "]}");
    }

    private String gastos(int cuantos) {
        return IntStream.range(0, cuantos).mapToObj(i ->
                "{\"fecha\":\"2026-01-05\",\"importe\":-1,\"descripcion\":\"Café ñ %d\",\"categoriaId\":%d}"
                        .formatted(i, comida)).collect(Collectors.joining(","));
    }

    private String traspaso() {
        return "{\"fecha\":\"2026-01-06\",\"importe\":-100,\"otraCuentaId\":%d}".formatted(ahorro);
    }

    private BigDecimal saldo(long cuenta) throws Exception {
        return new BigDecimal(get(ana, "/api/cuenta/" + cuenta).dato("$.saldo").toString());
    }

    private long inserts() {
        return jdbc.queryForObject("SHOW GLOBAL STATUS LIKE 'Com_insert'", (r, n) -> r.getLong(2));
    }

    @Test
    void muchosMovimientosSeGuardanEnPocasSentencias() throws Exception {
        long antes = inserts();
        Respuesta r = importar(gastos(600) + "," + traspaso());
        assertThat(r.estado()).as(r.cuerpo()).isLessThan(300);
        assertThat(inserts() - antes).isEqualTo(2);

        assertThat(saldo(corriente)).isEqualByComparingTo("300");
        assertThat(saldo(ahorro)).isEqualByComparingTo("100");
        Respuesta traspasos = get(ana, "/api/transacciones?tipo=TRANSFERENCIA");
        assertThat(traspasos.<Integer>dato("$.totalElementos")).isEqualTo(1);
        Respuesta ultimo = get(ana, "/api/transacciones?tipo=GASTO&q=599");
        assertThat(ultimo.<String>dato("$.contenido[0].descripcion")).isEqualTo("Café ñ 599");
        assertThat(ultimo.<Integer>dato("$.contenido[0].categoriaId")).isEqualTo((int) comida);
    }

    @Test
    void siUnaLineaFallaNoSeGuardaNinguna() throws Exception {
        assertThat(importar(gastos(3) + ",{\"fecha\":\"2026-01-05\",\"importe\":5,\"categoriaId\":" + comida + "}")
                .estado()).isEqualTo(400);
        assertThat(saldo(corriente)).isEqualByComparingTo("1000");
    }
}
