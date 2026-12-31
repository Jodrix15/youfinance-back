package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Las cifras que salen de consultas SQL, que los tests de servicios no pueden comprobar. */
class CifrasTest extends ApiTestBase {

    private Sesion ana;
    private long corriente, ahorro, broker, comida, ocio, sueldo, alquiler;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        corriente = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Corriente\",\"saldoInicial\":1000}");
        ahorro = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Ahorro\",\"saldoInicial\":0}");
        broker = crear(ana, "/api/cuenta", "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":0,\"tipo\":\"INVERSION\"}");
        comida = categoria("Comida", "GASTO", null);
        ocio = categoria("Ocio", "GASTO", null);
        sueldo = categoria("Sueldo", "INGRESO", "ACTIVO");
        alquiler = categoria("Alquiler", "INGRESO", "PASIVO");
        apuntar(corriente, "INGRESO", sueldo, "2000.50", "2026-01-31", "nómina enero");
        apuntar(corriente, "INGRESO", alquiler, "500", "2026-02-01", "piso");
        apuntar(corriente, "GASTO", comida, "80.25", "2026-01-31", "súper");
        apuntar(corriente, "GASTO", comida, "19.75", "2026-02-01", "mercado");
        apuntar(corriente, "GASTO", ocio, "30", "2025-12-31", "cine");
        transferir(corriente, ahorro, "300");
        transferir(corriente, broker, "200");
    }

    @Test
    void elSaldoEsElInicialMasLosMovimientos() throws Exception {
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldo")).isEqualByComparingTo("2870.50");
        assertThat(cifra("/api/cuenta/" + ahorro, "$.saldo")).isEqualByComparingTo("300");
        assertThat(cifra("/api/cuenta/" + broker, "$.saldo")).isEqualByComparingTo("200");
    }

    @Test
    void elPatrimonioNoCambiaPorTransferirYRestaSoloLaDeudaPendiente() throws Exception {
        assertThat(cifra("/api/dashboard/resumen", "$.patrimonioNeto")).isEqualByComparingTo("3370.50");
        crear(ana, "/api/deuda", """
                {"nombreDeuda":"Coche","importe":1000,"cantidadPagada":400,"acreedor":"Banco",
                 "frecuencia":"MENSUAL","cuota":100}""");
        assertThat(cifra("/api/dashboard/resumen", "$.capitalDeuda")).isEqualByComparingTo("600");
        assertThat(cifra("/api/dashboard/resumen", "$.patrimonioNeto")).isEqualByComparingTo("2770.50");
    }

    @Test
    void losTotalesDeUnMesNoIncluyenLosDeAlLadoNiLasTransferencias() throws Exception {
        String enero = "/api/transacciones?anio=2026&mes=1";
        assertThat(cifra(enero, "$.ingresos")).isEqualByComparingTo("2000.50");
        assertThat(cifra(enero, "$.gastos")).isEqualByComparingTo("80.25");
        assertThat(cifra(enero, "$.diferencia")).isEqualByComparingTo("1920.25");
        assertThat(cifra("/api/cuenta/resumen?anio=2026&mes=1", "$.gastos")).isEqualByComparingTo("80.25");
    }

    @Test
    void losTotalesSonDeTodoElFiltroYNoDeLaPagina() throws Exception {
        String ruta = "/api/transacciones?tipo=GASTO&size=1";
        assertThat(get(ana, ruta).<List<?>>dato("$.contenido")).hasSize(1);
        assertThat(cifra(ruta, "$.totalElementos")).isEqualByComparingTo("3");
        assertThat(cifra(ruta, "$.gastos")).isEqualByComparingTo("130");
    }

    @Test
    void ordenarPorCategoriaNoEscondeLasTransferencias() throws Exception {
        assertThat(cifra("/api/transacciones?sort=categoria.nombreCategoria,asc&size=50", "$.contenido.length()"))
                .isEqualByComparingTo("7");
    }

    @Test
    void sinCuentaCadaTransferenciaSaleUnaVezYConCuentaSaleSuApunte() throws Exception {
        String todas = "/api/transacciones?tipo=TRANSFERENCIA&sort=fechaTransaccion,desc";
        assertThat(cifra(todas, "$.totalElementos")).isEqualByComparingTo("2");
        assertThat(get(ana, todas).<List<?>>dato("$.contenido[?(@.importe > 0)]")).isEmpty();
        assertThat(cifra(todas, "$.dias[0].movimientos")).isEqualByComparingTo("2");
        assertThat(cifra(todas + "&cuentaId=" + ahorro, "$.totalElementos")).isEqualByComparingTo("1");
        assertThat(cifra(todas + "&cuentaId=" + ahorro, "$.contenido[0].importe")).isEqualByComparingTo("300");
    }

    @Test
    void conVariasCuentasUnaTransferenciaEntreEllasSaleUnaVez() throws Exception {
        String dos = "/api/transacciones?tipo=TRANSFERENCIA&cuentaId=" + corriente + "," + ahorro;
        assertThat(cifra(dos, "$.totalElementos")).isEqualByComparingTo("2");
        assertThat(get(ana, dos).<List<?>>dato("$.contenido[?(@.importe > 0)]")).isEmpty();
        // Las dos vienen de una cuenta que no está en el filtro: salen como entradas.
        String destinos = "/api/transacciones?cuentaId=" + ahorro + "," + broker;
        assertThat(cifra(destinos, "$.totalElementos")).isEqualByComparingTo("2");
        assertThat(get(ana, destinos).<List<?>>dato("$.contenido[?(@.importe < 0)]")).isEmpty();
    }

    @Test
    void filtraPorVariosTiposYCategorias() throws Exception {
        assertThat(cifra("/api/transacciones?tipo=GASTO,INGRESO", "$.totalElementos")).isEqualByComparingTo("5");
        String categorias = "/api/transacciones?categoriaId=" + ocio + "," + alquiler;
        assertThat(cifra(categorias, "$.totalElementos")).isEqualByComparingTo("2");
        assertThat(cifra(categorias, "$.diferencia")).isEqualByComparingTo("470");
        assertThat(cifra(categorias, "$.dias.length()")).isEqualByComparingTo("2");
    }

    @Test
    void filtraPorFechasEImporteConLosLimitesIncluidos() throws Exception {
        String fechas = "/api/transacciones?tipo=GASTO,INGRESO&desde=2025-12-31&hasta=2026-01-31";
        assertThat(cifra(fechas, "$.totalElementos")).isEqualByComparingTo("3");
        assertThat(cifra(fechas, "$.gastos")).isEqualByComparingTo("110.25");
        // El importe se compara sin signo.
        String importes = "/api/transacciones?tipo=GASTO,INGRESO&importeMin=30&importeMax=500";
        assertThat(cifra(importes, "$.totalElementos")).isEqualByComparingTo("3");
        assertThat(cifra(importes, "$.dias.length()")).isEqualByComparingTo("3");
    }

    @Test
    void unFiltroMalEscritoEsUnaPeticionIncorrecta() throws Exception {
        for (String malo : List.of("tipo=NADA", "cuentaId=x", "desde=ayer", "importeMin=mucho")) {
            assertThat(get(ana, "/api/transacciones?" + malo).estado()).as(malo).isEqualTo(400);
        }
    }

    @Test
    void ordenaPorCuenta() throws Exception {
        assertThat(get(ana, "/api/transacciones?sort=cuenta.nombreCuenta,asc").estado()).isEqualTo(200);
    }

    @Test
    void cambiarVariosALaVezGuardaTodosONinguno() throws Exception {
        List<Integer> gastos = get(ana, "/api/transacciones?tipo=GASTO").dato("$.contenido[*].id");
        Respuesta bien = enviar(ana, HttpMethod.PATCH, "/api/transacciones",
                "{\"ids\":%s,\"categoriaId\":%d,\"cuentaId\":%d}".formatted(gastos, ocio, ahorro));
        assertThat(bien.estado()).as(bien.cuerpo()).isEqualTo(204);
        assertThat(cifra("/api/cuenta/" + ahorro, "$.saldo")).isEqualByComparingTo("170");
        assertThat(get(ana, "/api/dashboard/gastos-categoria").cuerpo()).doesNotContain("Comida");

        // Con un ingreso por medio, la categoría de gasto no vale: no cambia ninguno.
        List<Integer> todos = get(ana, "/api/transacciones?anio=2026&mes=1&sort=id,desc").dato("$.contenido[*].id");
        Respuesta mal = enviar(ana, HttpMethod.PATCH, "/api/transacciones",
                "{\"ids\":%s,\"fecha\":\"2020-01-01\",\"categoriaId\":%d}".formatted(todos, comida));
        assertThat(mal.estado()).isEqualTo(400);
        assertThat(cifra("/api/transacciones?anio=2020", "$.totalElementos")).isEqualByComparingTo("0");
    }

    @Test
    void borrarVariosQuitaTambienLaOtraParteDeLasTransferencias() throws Exception {
        List<Integer> ids = get(ana, "/api/transacciones?anio=2026&mes=1").dato("$.contenido[*].id");
        assertThat(enviar(ana, HttpMethod.POST, "/api/transacciones/borrado", "{\"ids\":%s}".formatted(ids)).estado())
                .isEqualTo(204);
        assertThat(cifra("/api/cuenta/" + ahorro, "$.saldo")).isEqualByComparingTo("0");
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldo")).isEqualByComparingTo("1450.25");
        assertThat(enviar(ana, HttpMethod.POST, "/api/transacciones/borrado", "{\"ids\":[]}").estado()).isEqualTo(400);
    }

    @Test
    void partirUnGastoReparteLasCategoriasSinTocarElSaldo() throws Exception {
        int id = get(ana, "/api/transacciones?anio=2026&mes=1&tipo=GASTO").<Integer>dato("$.contenido[0].id");
        String ruta = "/api/transacciones/" + id + "/partes";
        String partes = "{\"partes\":[{\"categoriaId\":%d,\"importe\":60.25,\"descripcion\":\"súper\"},{\"categoriaId\":%d,\"importe\":%s}]}";
        assertThat(enviar(ana, HttpMethod.POST, ruta, partes.formatted(comida, ocio, "19")).estado()).isEqualTo(400);
        assertThat(enviar(registrar("eva"), HttpMethod.POST, ruta, partes.formatted(comida, ocio, "20")).estado())
                .isIn(403, 404);
        Respuesta r = enviar(ana, HttpMethod.POST, ruta, partes.formatted(comida, ocio, "20"));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(204);
        assertThat(cifra("/api/cuenta/" + corriente, "$.saldo")).isEqualByComparingTo("2870.50");
        String enero = "/api/dashboard/gastos-categoria?anio=2026&mes=1";
        assertThat(cifra(enero, "$[0].total")).isEqualByComparingTo("60.25");
        assertThat(cifra(enero, "$[1].total")).isEqualByComparingTo("20");
    }

    @Test
    void elGastoPorCategoriaVaDeMayorAMenor() throws Exception {
        Respuesta r = get(ana, "/api/dashboard/gastos-categoria");
        assertThat(r.cuerpo()).containsSubsequence("Comida", "Ocio").doesNotContain("Sueldo");
        assertThat(get(ana, "/api/dashboard/gastos-categoria?anio=2026&mes=2").cuerpo())
                .contains("Comida").doesNotContain("Ocio");
    }

    @Test
    void losIngresosSeRepartenPorFamilia() throws Exception {
        String ruta = "/api/ingresos/resumen?anio=2026";
        assertThat(cifra(ruta, "$.total")).isEqualByComparingTo("2500.50");
        assertThat(get(ana, "/api/ingresos/evolucion").<List<?>>dato("$")).hasSize(2);
    }

    @Test
    void unPresupuestoSeEditaSinDuplicarPartidas() throws Exception {
        long id = crear(ana, "/api/presupuesto", presupuesto(comida, 100));
        Respuesta r = enviar(ana, HttpMethod.PUT, "/api/presupuesto/" + id, presupuesto(ocio, 40));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(get(ana, "/api/presupuesto/" + id).<List<?>>dato("$.partidas")).hasSize(1);
        assertThat(enviar(ana, HttpMethod.DELETE, "/api/presupuesto/" + id, null).estado()).isEqualTo(204);
        assertThat(get(ana, "/api/presupuesto").cuerpo()).isEqualTo("[]");
    }

    @Test
    void unaCategoriaConMovimientosNoSeBorraNiCambiaDeTipo() throws Exception {
        String ruta = "/api/categoria/" + comida;
        assertThat(enviar(ana, HttpMethod.DELETE, ruta, null).estado()).isEqualTo(409);
        assertThat(enviar(ana, HttpMethod.PUT, ruta,
                "{\"nombre\":\"Comida\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"ACTIVO\"}").estado()).isEqualTo(409);
        assertThat(enviar(ana, HttpMethod.PUT, ruta, "{\"nombre\":\"Súper\",\"tipo\":\"GASTO\"}").estado())
                .isEqualTo(200);
    }

    @Test
    void unRecurrentePasaPorAltaCambioDePrecioYBaja() throws Exception {
        long id = crear(ana, "/api/recurrente", """
                {"nombre":"Luz","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                 "fechaPrimerPago":"2025-01-05","importeInicial":50}""".formatted(comida));
        String ruta = "/api/recurrente/" + id;
        assertThat(cifra("/api/recurrente/resumen?tipo=RECURRENTE", "$.gastoMensual")).isEqualByComparingTo("50");
        assertThat(enviar(ana, HttpMethod.PATCH, ruta + "/precio",
                "{\"importe\":60,\"fechaVariacionImporte\":\"2025-06-01\"}").estado()).isEqualTo(200);
        assertThat(enviar(ana, HttpMethod.PUT, ruta, """
                {"nombre":"Luz","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                 "fechaPrimerPago":"2025-01-05","active":false}""".formatted(comida)).estado()).isEqualTo(200);
        assertThat(cifra("/api/recurrente/resumen?tipo=RECURRENTE", "$.gastoMensual")).isEqualByComparingTo("0");
    }

    private BigDecimal cifra(String ruta, String dato) throws Exception {
        Respuesta r = get(ana, ruta);
        assertThat(r.estado()).as(ruta + " " + r.cuerpo()).isEqualTo(200);
        return new BigDecimal(r.<Object>dato(dato).toString());
    }

    private long categoria(String nombre, String tipo, String origen) throws Exception {
        return crear(ana, "/api/categoria", "{\"nombre\":\"%s\",\"tipo\":\"%s\"%s}".formatted(nombre, tipo,
                origen == null ? "" : ",\"origenIngreso\":\"" + origen + "\""));
    }

    private void apuntar(long cuenta, String tipo, long categoria, String importe, String fecha, String nota)
            throws Exception {
        crear(ana, "/api/cuenta/" + cuenta + "/transacciones", """
                {"tipoMovimiento":"%s","categoriaId":%d,"importe":%s,"descripcion":"%s","fecha":"%s"}"""
                .formatted(tipo, categoria, importe, nota, fecha));
    }

    private void transferir(long origen, long destino, String importe) throws Exception {
        crear(ana, "/api/cuenta/" + origen + "/transacciones", """
                {"tipoMovimiento":"TRANSFERENCIA","cuentaDestinoId":%d,"importe":%s,"fecha":"2026-01-15"}"""
                .formatted(destino, importe));
    }

    private static String presupuesto(long categoria, int importe) {
        return """
                {"nombre":"Enero","periodo":"MENSUAL","anio":2026,"mes":1,"cantidadBase":300,
                 "descontarGastosFijos":false,"partidas":[{"categoriaId":%d,"importe":%d}]}"""
                .formatted(categoria, importe);
    }
}
