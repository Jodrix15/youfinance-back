package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Borrar una categoría en uso pasando antes a otra todo lo que la usa. */
class BorrarCategoriaTest extends ApiTestBase {

    private Sesion ana;
    private long corriente, broker, super_, comida;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        corriente = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Corriente\",\"saldoInicial\":1000}");
        broker = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
        super_ = categoria("Súper", "GASTO", null);
        comida = categoria("Comida", "GASTO", null);
        apuntar(corriente, "GASTO", super_, "80.25");
        apuntar(corriente, "GASTO", super_, "10");
        apuntar(corriente, "GASTO", comida, "5");
    }

    @Test
    void sinDestinoNoSeBorraSiEstaEnUso() throws Exception {
        assertThat(borrar(super_, null).estado()).isEqualTo(409);
        // Solo en un presupuesto también es estar en uso.
        long regalos = categoria("Regalos", "GASTO", null);
        presupuesto(regalos, "20");
        assertThat(borrar(regalos, null).estado()).isEqualTo(409);
        assertThat(borrar(categoria("Libre", "GASTO", null), null).estado()).isEqualTo(204);
    }

    @Test
    void pasaMovimientosYRecurrentesSinCambiarLasCifras() throws Exception {
        long luz = crear(ana, "/api/recurrente", """
                {"nombre":"Cesta","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                 "fechaPrimerPago":"2026-01-01","importeInicial":50}""".formatted(super_));
        String saldo = get(ana, "/api/cuenta/" + corriente).cuerpo();

        assertThat(borrar(super_, comida).estado()).isEqualTo(204);

        assertThat(get(ana, "/api/categoria").cuerpo()).doesNotContain("Súper");
        Respuesta movimientos = get(ana, "/api/transacciones?categoriaId=" + comida);
        assertThat(movimientos.<Integer>dato("$.totalElementos")).isEqualTo(3);
        assertThat(cifra(movimientos, "$.gastos")).isEqualByComparingTo("95.25");
        assertThat(get(ana, "/api/recurrente/" + luz).cuerpo()).contains("Comida").doesNotContain("Súper");
        assertThat(get(ana, "/api/cuenta/" + corriente).cuerpo()).isEqualTo(saldo);
    }

    @Test
    void enUnPresupuestoConLasDosSumaLasPartidas() throws Exception {
        long conLasDos = presupuesto(super_, "100", comida, "40");
        long soloUna = presupuesto(super_, "70");

        assertThat(borrar(super_, comida).estado()).isEqualTo(204);

        Respuesta sumado = get(ana, "/api/presupuesto/" + conLasDos);
        assertThat(sumado.<List<Object>>dato("$.partidas")).hasSize(1);
        assertThat(sumado.<Integer>dato("$.partidas[0].categoriaId")).isEqualTo((int) comida);
        assertThat(cifra(sumado, "$.partidas[0].importe")).isEqualByComparingTo("140");
        Respuesta cambiado = get(ana, "/api/presupuesto/" + soloUna);
        assertThat(cambiado.<Integer>dato("$.partidas[0].categoriaId")).isEqualTo((int) comida);
        assertThat(cifra(cambiado, "$.partidas[0].importe")).isEqualByComparingTo("70");
    }

    @Test
    void laInversionSinNombreConservaElDeLaCategoria() throws Exception {
        long fondos = categoria("Fondos", "INVERSION", null);
        long cartera = categoria("Cartera", "INVERSION", null);
        long sinNombre = posicion(fondos, "");
        long conNombre = posicion(fondos, "Mundo");

        assertThat(borrar(fondos, cartera).estado()).isEqualTo(204);

        Respuesta primera = get(ana, "/api/inversion/" + sinNombre);
        assertThat(primera.<String>dato("$.nombre")).isEqualTo("Fondos");
        assertThat(primera.<String>dato("$.categoriaNombre")).isEqualTo("Cartera");
        assertThat(get(ana, "/api/inversion/" + conNombre).<String>dato("$.nombre")).isEqualTo("Mundo");
    }

    @Test
    void elDestinoTieneQueSerOtraDelMismoTipo() throws Exception {
        long sueldo = categoria("Sueldo", "INGRESO", "ACTIVO");
        assertThat(borrar(super_, super_).estado()).isEqualTo(400);
        assertThat(borrar(super_, sueldo).estado()).isEqualTo(400);
        assertThat(borrar(super_, 999_999_999L).estado()).isEqualTo(404);
        assertThat(usos(super_, "movimientos")).containsExactly(2);
    }

    @Test
    void losIngresosDeUnaCuentaDeInversionSiguenEnSuFamilia() throws Exception {
        long dividendos = categoria("Dividendos", "INGRESO", "INVERSION");
        long intereses = categoria("Intereses", "INGRESO", "INVERSION");
        long sueldo = categoria("Sueldo", "INGRESO", "ACTIVO");
        apuntar(broker, "INGRESO", dividendos, "12");

        assertThat(borrar(dividendos, sueldo).estado()).isEqualTo(409);
        assertThat(usos(dividendos, "movimientos")).containsExactly(1);
        assertThat(borrar(dividendos, intereses).estado()).isEqualTo(204);
        assertThat(usos(intereses, "movimientos")).containsExactly(1);
    }

    @Test
    void cuentaTodoLoQueUsaCadaCategoria() throws Exception {
        long dividendos = categoria("Dividendos", "INGRESO", "INVERSION");
        long fondos = categoria("Fondos", "INVERSION", null);
        long libre = categoria("Libre", "GASTO", null);
        apuntar(broker, "INGRESO", dividendos, "12");
        posicion(fondos, "Mundo");
        presupuesto(super_, "100", super_, "50");

        assertThat(usos(super_, "movimientos")).containsExactly(2);
        assertThat(usos(super_, "presupuestos")).containsExactly(1);
        assertThat(usos(super_, "soloFamiliaInversion")).containsExactly(false);
        assertThat(usos(dividendos, "soloFamiliaInversion")).containsExactly(true);
        assertThat(usos(fondos, "inversiones")).containsExactly(1);
        assertThat(usos(libre, "movimientos")).isEmpty();
    }

    @Test
    void elFiltroPorCategoriaSeSumaALosDemas() throws Exception {
        assertThat(get(ana, "/api/transacciones?categoriaId=" + super_).<Integer>dato("$.totalElementos")).isEqualTo(2);
        Respuesta otroMes = get(ana, "/api/transacciones?anio=2026&mes=2&categoriaId=" + super_);
        assertThat(otroMes.<Integer>dato("$.totalElementos")).isZero();
        Respuesta dias = get(ana, "/api/transacciones?categoriaId=" + super_);
        assertThat(dias.<Integer>dato("$.dias[0].movimientos")).isEqualTo(2);
    }

    private List<Object> usos(long categoria, String campo) throws Exception {
        return get(ana, "/api/categoria/usos").dato("$[?(@.categoriaId == %d)].%s".formatted(categoria, campo));
    }

    private Respuesta borrar(long id, Long destino) throws Exception {
        return enviar(ana, HttpMethod.DELETE,
                "/api/categoria/" + id + (destino == null ? "" : "?destinoId=" + destino), null);
    }

    private static BigDecimal cifra(Respuesta r, String ruta) {
        return new BigDecimal(r.dato(ruta).toString());
    }

    private long categoria(String nombre, String tipo, String familia) throws Exception {
        return crear(ana, "/api/categoria", "{\"nombre\":\"%s\",\"tipo\":\"%s\"%s}"
                .formatted(nombre, tipo, familia == null ? "" : ",\"origenIngreso\":\"" + familia + "\""));
    }

    private void apuntar(long cuenta, String tipo, long categoria, String importe) throws Exception {
        crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"%s","categoriaId":%d,"importe":%s,"descripcion":"x","fecha":"2026-01-10"}"""
                .formatted(tipo, categoria, importe));
    }

    private long posicion(long categoria, String nombre) throws Exception {
        return crear(ana, "/api/inversion", """
                {"categoriaId":%d,"nombre":"%s","capitalAportado":100,"capitalTotal":120,"cuentaId":%d}"""
                .formatted(categoria, nombre, broker));
    }

    /** Pares de categoría e importe. */
    private long presupuesto(Object... partidas) throws Exception {
        StringBuilder json = new StringBuilder();
        for (int i = 0; i < partidas.length; i += 2) {
            json.append(i == 0 ? "" : ",")
                    .append("{\"categoriaId\":%s,\"importe\":%s}".formatted(partidas[i], partidas[i + 1]));
        }
        return crear(ana, "/api/presupuesto", """
                {"nombre":"Enero","periodo":"MENSUAL","anio":2026,"mes":1,"cantidadBase":300,
                 "descontarGastosFijos":false,"partidas":[%s]}""".formatted(json));
    }
}
