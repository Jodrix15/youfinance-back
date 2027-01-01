package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** Cada usuario solo ve y toca lo suyo. Ana tiene datos de todo; Luis intenta llegar a ellos. */
class AislamientoTest extends ApiTestBase {

    /** Rutas con id que no son de un usuario concreto: las protege el rol de administrador. */
    private static final Set<String> SOLO_ADMIN = Set.of(
            "PATCH /api/feedback/{id}/estado", "POST /api/admin/usuarios/{id}/contrasena-temporal");

    private static final List<String> LISTADOS = List.of(
            "/api/cuenta", "/api/categoria", "/api/categoria/usos", "/api/categoria/grupos", "/api/deuda", "/api/recurrente", "/api/presupuesto",
            "/api/inversion", "/api/inversion/cuentas", "/api/transacciones/todas", "/api/cuenta/resumen",
            "/api/inversion/resumen", "/api/deuda/resumen", "/api/ingresos/resumen", "/api/ingresos/por-categoria",
            "/api/dashboard/resumen", "/api/dashboard/gastos-categoria",
            "/api/patrimonio", "/api/patrimonio/evolucion", "/api/hucha", "/api/prestamo");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping rutas;

    private Sesion ana;
    private Sesion luis;
    private long cuenta, broker, gasto, ingreso, fondos, movimiento, deuda, recurrente, presupuesto, posicion, grupo, hucha, archivada, apunteHucha, prestamo, devolucion, ingresoDeAna;

    private record Intento(HttpMethod metodo, String patron, String json, Object... ids) {
        String ruta() {
            String ruta = patron;
            for (Object id : ids) {
                ruta = ruta.replaceFirst("\\{\\w+}", id.toString());
            }
            return ruta;
        }

        String clave() {
            return metodo + " " + patron;
        }
    }

    @BeforeEach
    void datosDeAna() throws Exception {
        ana = registrar("ana");
        luis = registrar("luis");
        cuenta = crear(ana, "/api/cuenta", cuentaJson("Nómina"));
        broker = crear(ana, "/api/cuenta", brokerJson());
        gasto = crear(ana, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        ingreso = crear(ana, "/api/categoria", "{\"nombre\":\"Sueldo\",\"tipo\":\"INGRESO\",\"origenIngreso\":\"ACTIVO\"}");
        fondos = crear(ana, "/api/categoria", "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\"}");
        grupo = crear(ana, "/api/categoria/grupos", "{\"nombre\":\"Casa\",\"tipo\":\"GASTO\"}");
        ingresoDeAna = crear(ana, "/api/cuenta/" + cuenta + "/transacciones", movimientoJson("INGRESO", ingreso));
        movimiento = crear(ana, "/api/cuenta/" + cuenta + "/transacciones", movimientoJson("GASTO", gasto));
        deuda = crear(ana, "/api/deuda", deudaJson());
        recurrente = crear(ana, "/api/recurrente", recurrenteJson(gasto));
        presupuesto = crear(ana, "/api/presupuesto", presupuestoJson(gasto));
        posicion = crear(ana, "/api/inversion", posicionJson(fondos, broker));
        grupo = crear(ana, "/api/patrimonio/grupos", "{\"nombre\":\"Viaje\",\"deDeudas\":false}");
        Respuesta r = enviar(ana, HttpMethod.POST, "/api/hucha", huchasJson(cuenta));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(201);
        hucha = r.<Integer>dato("$.huchas[0].id");
        archivada = r.<Integer>dato("$.huchas[1].id");
        apunteHucha = get(ana, "/api/hucha/" + hucha + "/actividad").<Integer>dato("$.apuntes[0].movimientoId");
        enviar(ana, HttpMethod.POST, "/api/hucha/" + archivada + "/archivo", null);
        prestamo = crear(ana, "/api/prestamo", prestamoJson(cuenta));
        devolucion = enviar(ana, HttpMethod.POST, "/api/prestamo/" + prestamo + "/cobro", cobroJson(cuenta))
                .<Integer>dato("$.cobros[0].id");
    }

    @Test
    void nadieLlegaALosDatosDeOtroPorSuId() throws Exception {
        List<String> antes = fotoDeAna();
        for (Intento i : intentos()) {
            Respuesta r = enviar(luis, i.metodo(), i.ruta(), i.json());
            assertThat(r.estado()).as(i.clave() + " " + r.cuerpo()).isIn(403, 404);
        }
        Respuesta csv = enviar(luis, multipart("/api/cuenta/" + cuenta + "/importacion/lectura")
                .file(new MockMultipartFile("archivo", "m.csv", "text/csv", "Fecha;Concepto;Importe\n01/01/2026;a;-1".getBytes())));
        assertThat(csv.estado()).as(csv.cuerpo()).isIn(403, 404);
        assertThat(fotoDeAna()).isEqualTo(antes);
    }

    /** Si se añade una ruta con id y nadie la mete en intentos(), este test falla. */
    @Test
    void todasLasRutasConIdEstanProbadas() {
        Set<String> probadas = intentos().stream().map(Intento::clave).collect(Collectors.toCollection(TreeSet::new));
        probadas.add("POST /api/cuenta/{cuentaId}/importacion/lectura");
        probadas.addAll(SOLO_ADMIN);
        Set<String> existentes = rutasDeLaApi().stream()
                .filter(r -> r.contains("{")).collect(Collectors.toCollection(TreeSet::new));
        assertThat(probadas).isEqualTo(existentes);
    }

    @Test
    void sinSesionNoSeLlegaANada() throws Exception {
        for (String ruta : rutasDeLaApi()) {
            if (ruta.contains(" /api/auth/")) {
                continue;
            }
            String[] partes = ruta.split(" ");
            Respuesta r = enviar(null, HttpMethod.valueOf(partes[0]), partes[1].replaceAll("\\{\\w+}", "1"), "{}");
            assertThat(r.estado()).as(ruta).isEqualTo(401);
        }
    }

    @Test
    void losListadosYTotalesNoMezclanUsuarios() throws Exception {
        Sesion nadie = registrar("nadie");
        for (String ruta : LISTADOS) {
            Respuesta deLuis = get(luis, ruta);
            assertThat(deLuis.estado()).as(ruta + " " + deLuis.cuerpo()).isEqualTo(200);
            assertThat(deLuis.cuerpo()).as(ruta).isEqualTo(get(nadie, ruta).cuerpo());
            assertThat(deLuis.cuerpo()).as(ruta).isNotEqualTo(get(ana, ruta).cuerpo());
        }
        // Tampoco filtrando por la cuenta de otra persona.
        assertThat(get(luis, "/api/transacciones?cuentaId=" + cuenta).<Integer>dato("$.totalElementos")).isZero();
        assertThat(get(ana, "/api/transacciones?cuentaId=" + cuenta).<Integer>dato("$.totalElementos")).isEqualTo(4);
    }

    @Test
    void noSePuedenEnlazarDatosPropiosConLosDeOtro() throws Exception {
        List<String> antes = fotoDeAna();
        long suCuenta = crear(luis, "/api/cuenta", cuentaJson("De Luis"));
        long suBroker = crear(luis, "/api/cuenta", brokerJson());
        long suGasto = crear(luis, "/api/categoria", "{\"nombre\":\"Comida\",\"tipo\":\"GASTO\"}");
        long suDeuda = crear(luis, "/api/deuda", deudaJson());
        String suyos = "/api/cuenta/" + suCuenta;

        prohibido(suyos + "/transacciones", movimientoJson("GASTO", gasto));
        prohibido(suyos + "/transacciones", transferenciaJson(cuenta));
        prohibido(suyos + "/importacion",
                "{\"movimientos\":[{\"fecha\":\"2026-01-10\",\"importe\":-5,\"otraCuentaId\":%d}]}".formatted(cuenta));
        long suMovimiento = crear(luis, suyos + "/transacciones", movimientoJson("GASTO", suGasto));
        prohibido("/api/transacciones/borrado", "{\"ids\":[%d,%d]}".formatted(suMovimiento, movimiento));
        for (String cambio : List.of(
                "\"ids\":[%d,%d],\"descripcion\":\"robado\"".formatted(suMovimiento, movimiento),
                "\"ids\":[%d],\"categoriaId\":%d".formatted(suMovimiento, gasto),
                "\"ids\":[%d],\"cuentaId\":%d".formatted(suMovimiento, cuenta))) {
            Respuesta r = enviar(luis, HttpMethod.PATCH, "/api/transacciones", "{" + cambio + "}");
            assertThat(r.estado()).as(cambio + " " + r.cuerpo()).isIn(403, 404);
        }
        for (String borrado : List.of(suGasto + "?destinoId=" + gasto, gasto + "?destinoId=" + suGasto)) {
            Respuesta r = enviar(luis, HttpMethod.DELETE, "/api/categoria/" + borrado, null);
            assertThat(r.estado()).as(borrado + " " + r.cuerpo()).isIn(403, 404);
        }
        prohibido("/api/categoria", "{\"nombre\":\"X\",\"tipo\":\"GASTO\",\"grupoId\":%d}".formatted(grupo));
        for (String orden : List.of(
                "{\"grupoId\":%d,\"categorias\":[%d]}".formatted(grupo, suGasto),
                "{\"grupoId\":null,\"categorias\":[%d,%d]}".formatted(suGasto, gasto))) {
            Respuesta r = enviar(luis, HttpMethod.PUT, "/api/categoria/orden",
                    "{\"tipo\":\"GASTO\",\"grupos\":[%s]}".formatted(orden));
            assertThat(r.estado()).as(orden + " " + r.cuerpo()).isEqualTo(409);
        }
        prohibido("/api/hucha", huchasJson(cuenta));
        prohibido("/api/hucha/asignacion",
                "{\"aHuchaId\":%d,\"importe\":1,\"fecha\":\"2026-01-10\",\"enPresupuesto\":true}".formatted(hucha));
        prohibido("/api/hucha/asignacion",
                "{\"desdeHuchaId\":%d,\"importe\":1,\"fecha\":\"2026-01-10\",\"enPresupuesto\":true}".formatted(hucha));
        prohibido(suyos + "/transacciones",
                movimientoJson("GASTO", suGasto).replace("}", ",\"huchaId\":%d}".formatted(hucha)));
        prohibido(suyos + "/importacion",
                "{\"movimientos\":[{\"fecha\":\"2026-01-10\",\"importe\":-5,\"huchaId\":%d}]}".formatted(hucha));
        assertThat(enviar(luis, HttpMethod.PUT, "/api/hucha/orden", "{\"ids\":[%d]}".formatted(hucha)).estado()).isEqualTo(409);
        assertThat(get(luis, "/api/transacciones?categoriaId=" + gasto).<Integer>dato("$.totalElementos")).isZero();
        prohibido("/api/recurrente", recurrenteJson(gasto));
        long suRecurrente = crear(luis, "/api/recurrente", recurrenteJson(suGasto));
        prohibido("/api/recurrente/" + suRecurrente + "/pagos",
                "{\"mes\":\"2026-01\",\"cuentaId\":%d,\"importe\":1,\"fecha\":\"2026-01-10\"}".formatted(cuenta));
        Respuesta enlace = enviar(luis, HttpMethod.PUT, "/api/recurrente/" + suRecurrente + "/pagos/2026-01",
                "{\"transaccionId\":%d}".formatted(movimiento));
        assertThat(enlace.estado()).as(enlace.cuerpo()).isEqualTo(403);
        prohibido("/api/prestamo", prestamoJson(cuenta));
        long suPrestamo = crear(luis, "/api/prestamo", prestamoJson(suCuenta));
        prohibido("/api/prestamo/" + suPrestamo + "/cobro", cobroJson(cuenta));
        prohibido("/api/prestamo/" + suPrestamo + "/cobro", "{\"transaccionId\":%d}".formatted(ingresoDeAna));
        prohibido("/api/presupuesto", presupuestoJson(gasto));
        prohibido("/api/inversion", posicionJson(fondos, suBroker));
        prohibido("/api/deuda/" + suDeuda + "/pago", pagoJson(cuenta, suGasto));
        prohibido("/api/deuda/" + suDeuda + "/pago", pagoJson(suCuenta, gasto));
        prohibido("/api/inversion/cuentas/" + suBroker + "/retirada", retiradaJson(null, cuenta));
        prohibido("/api/inversion/cuentas/" + suBroker + "/retirada", retiradaJson(posicion, suCuenta));
        prohibido("/api/cuenta", """
                {"nombreCuenta":"B","saldoInicial":0,"tipo":"INVERSION","cuentaVinculadaId":%d}""".formatted(cuenta));
        prohibido("/api/cuenta/" + suCuenta + "/cierre", "{\"cuentaDestinoId\":%d}".formatted(cuenta));
        Respuesta aGrupoAjeno = enviar(luis, HttpMethod.PATCH, "/api/patrimonio/elementos/c-" + suCuenta,
                "{\"grupoId\":%d}".formatted(grupo));
        assertThat(aGrupoAjeno.estado()).as(aGrupoAjeno.cuerpo()).isIn(403, 404);
        assertThat(fotoDeAna()).isEqualTo(antes);
    }

    private void prohibido(String ruta, String json) throws Exception {
        Respuesta r = enviar(luis, HttpMethod.POST, ruta, json);
        assertThat(r.estado()).as(ruta + " " + json + " " + r.cuerpo()).isIn(403, 404);
    }

    private List<Intento> intentos() {
        HttpMethod get = HttpMethod.GET, post = HttpMethod.POST, put = HttpMethod.PUT, delete = HttpMethod.DELETE;
        String mov = movimientoJson("GASTO", gasto);
        return List.of(
                new Intento(get, "/api/cuenta/{id}", null, cuenta),
                new Intento(put, "/api/cuenta/{id}", cuentaJson("Robada"), cuenta),
                new Intento(delete, "/api/cuenta/{id}", null, cuenta),
                new Intento(get, "/api/cuenta/{id}/transacciones", null, cuenta),
                new Intento(post, "/api/cuenta/{id}/transacciones", mov, cuenta),
                new Intento(get, "/api/cuenta/{id}/transacciones/{transaccionId}", null, cuenta, movimiento),
                new Intento(put, "/api/cuenta/{id}/transacciones/{transaccionId}", mov, cuenta, movimiento),
                new Intento(delete, "/api/cuenta/{id}/transacciones/{transaccionId}", null, cuenta, movimiento),
                new Intento(delete, "/api/cuenta/{cuentaId}/importacion/recordadas/{id}", null, cuenta, 1),
                new Intento(post, "/api/cuenta/{cuentaId}/importacion",
                        "{\"movimientos\":[{\"fecha\":\"2026-01-10\",\"importe\":-5,\"categoriaId\":%d}]}".formatted(gasto), cuenta),
                new Intento(post, "/api/transacciones/{id}/partes",
                        "{\"partes\":[{\"categoriaId\":%1$d,\"importe\":1},{\"categoriaId\":%1$d,\"importe\":1}]}".formatted(gasto), movimiento),
                new Intento(put, "/api/categoria/{id}", "{\"nombre\":\"Robada\",\"tipo\":\"GASTO\"}", gasto),
                new Intento(delete, "/api/categoria/{id}", null, fondos),
                new Intento(put, "/api/categoria/grupos/{id}", "{\"nombre\":\"Robado\",\"tipo\":\"GASTO\"}", grupo),
                new Intento(delete, "/api/categoria/grupos/{id}", null, grupo),
                new Intento(get, "/api/deuda/{id}", null, deuda),
                new Intento(put, "/api/deuda/{id}", deudaJson(), deuda),
                new Intento(delete, "/api/deuda/{id}", null, deuda),
                new Intento(post, "/api/deuda/{id}/pago", pagoJson(cuenta, gasto), deuda),
                new Intento(get, "/api/recurrente/{id}", null, recurrente),
                new Intento(put, "/api/recurrente/{id}", """
                        {"nombre":"Robado","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                         "fechaPrimerPago":"2026-01-01","active":false}""".formatted(gasto), recurrente),
                new Intento(HttpMethod.PATCH, "/api/recurrente/{id}/precio",
                        "{\"importe\":1,\"fechaVariacionImporte\":\"2026-02-01\"}", recurrente),
                new Intento(get, "/api/recurrente/{id}/pagos/{mes}/candidatos", null, recurrente, "2026-01"),
                new Intento(post, "/api/recurrente/{id}/pagos",
                        "{\"mes\":\"2026-01\",\"cuentaId\":%d,\"importe\":1,\"fecha\":\"2026-01-10\"}".formatted(cuenta), recurrente),
                new Intento(put, "/api/recurrente/{id}/pagos/{mes}",
                        "{\"transaccionId\":%d}".formatted(movimiento), recurrente, "2026-01"),
                new Intento(delete, "/api/recurrente/{id}/pagos/{mes}", null, recurrente, "2026-01"),
                new Intento(delete, "/api/recurrente/{id}", null, recurrente),
                new Intento(get, "/api/presupuesto/{id}", null, presupuesto),
                new Intento(put, "/api/presupuesto/{id}", presupuestoJson(gasto), presupuesto),
                new Intento(delete, "/api/presupuesto/{id}", null, presupuesto),
                new Intento(get, "/api/inversion/{id}", null, posicion),
                new Intento(put, "/api/inversion/{id}", "{\"valorActual\":1}", posicion),
                new Intento(put, "/api/inversion/{id}/cuenta", "{\"cuentaId\":null}", posicion),
                new Intento(get, "/api/inversion/{id}/precios", null, posicion),
                new Intento(post, "/api/inversion/{id}/operaciones", "{\"tipo\":\"COMPRA\",\"importe\":1}", posicion),
                new Intento(put, "/api/inversion/{id}/clasificacion", "{\"divisa\":\"USD\"}", posicion),
                new Intento(post, "/api/inversion/{id}/reparto",
                        "{\"tramos\":[{\"cuentaId\":%d,\"importe\":1}]}".formatted(broker), posicion),
                new Intento(delete, "/api/inversion/{id}", null, posicion),
                new Intento(get, "/api/inversion/cuentas/{cuentaId}", null, broker),
                new Intento(get, "/api/inversion/cuentas/{cuentaId}/rendimientos", null, broker),
                new Intento(post, "/api/inversion/cuentas/{cuentaId}/retirada", retiradaJson(null, cuenta), broker),
                new Intento(post, "/api/cuenta/{id}/cierre", "{}", cuenta),
                new Intento(delete, "/api/cuenta/{id}/cierre", null, cuenta),
                new Intento(get, "/api/deuda/{id}/cambios", null, deuda),
                new Intento(HttpMethod.PATCH, "/api/patrimonio/elementos/{clave}", "{\"nombre\":\"Robada\"}", "c-" + cuenta),
                new Intento(HttpMethod.PATCH, "/api/patrimonio/elementos/{clave}", "{\"oculta\":true}", "d-" + deuda),
                new Intento(get, "/api/patrimonio/elementos/{clave}/valores", null, "c-" + broker),
                new Intento(put, "/api/patrimonio/elementos/{clave}/valores",
                        "{\"meses\":[{\"mes\":\"2025-01\",\"valor\":1}]}", "c-" + broker),
                new Intento(put, "/api/patrimonio/grupos/{id}", "{\"nombre\":\"Robado\",\"deDeudas\":false}", grupo),
                new Intento(delete, "/api/patrimonio/grupos/{id}", null, grupo),
                new Intento(post, "/api/transacciones/{id}/prestamos",
                        "{\"personas\":[{\"quien\":\"X\",\"importe\":1}]}", movimiento),
                new Intento(put, "/api/prestamo/{id}", prestamoJson(cuenta), prestamo),
                new Intento(delete, "/api/prestamo/{id}", null, prestamo),
                new Intento(post, "/api/prestamo/{id}/cobro", cobroJson(cuenta), prestamo),
                new Intento(delete, "/api/prestamo/{id}/cobro/{transaccionId}", null, prestamo, devolucion),
                new Intento(post, "/api/prestamo/{id}/perdido", null, prestamo),
                new Intento(delete, "/api/prestamo/{id}/perdido", null, prestamo),
                new Intento(get, "/api/hucha/{id}/actividad", null, hucha),
                new Intento(put, "/api/hucha/{id}", "{\"nombre\":\"Robada\",\"imagen\":\"viaje\",\"bajaAlGastar\":true}", hucha),
                new Intento(delete, "/api/hucha/{id}", null, hucha),
                new Intento(post, "/api/hucha/{id}/archivo", null, hucha),
                new Intento(delete, "/api/hucha/{id}/archivo", null, archivada),
                new Intento(delete, "/api/hucha/movimiento/{id}", null, apunteHucha),
                new Intento(get, "/api/hucha/cuenta/{cuentaId}/movimientos", null, cuenta),
                new Intento(put, "/api/hucha/cuenta/{cuentaId}", "{\"paraHuchas\":false}", cuenta));
    }

    /** Todas las rutas de los controladores de la app, como "GET /api/...". */
    private Set<String> rutasDeLaApi() {
        Set<String> todas = new TreeSet<>();
        rutas.getHandlerMethods().forEach((info, metodo) -> {
            if (metodo.getBeanType().getPackageName().startsWith("com.example.finanzas")) {
                info.getMethodsCondition().getMethods().forEach(m ->
                        info.getPatternValues().forEach(p -> todas.add(m + " " + p)));
            }
        });
        return todas;
    }

    private List<String> fotoDeAna() throws Exception {
        List<String> foto = new ArrayList<>();
        for (String ruta : LISTADOS) {
            foto.add(get(ana, ruta).cuerpo());
        }
        return foto;
    }

    private static String cuentaJson(String nombre) {
        return "{\"nombreCuenta\":\"%s\",\"saldoInicial\":1000}".formatted(nombre);
    }

    private static String huchasJson(long cuenta) {
        return """
                {"huchas":[{"cuentaId":%1$d,"nombre":"Viaje","imagen":"viaje","guardado":10,"bajaAlGastar":false,"faltaEnElSaldo":false,"todaLaCuenta":false},
                           {"cuentaId":%1$d,"nombre":"Vieja","imagen":"otra","guardado":0,"bajaAlGastar":false,"faltaEnElSaldo":false,"todaLaCuenta":false}]}""".formatted(cuenta);
    }

    private static String prestamoJson(long cuenta) {
        return "{\"quien\":\"Pablo\",\"importe\":50,\"fecha\":\"2026-01-10\",\"cuentaId\":%d}".formatted(cuenta);
    }

    private static String cobroJson(long cuenta) {
        return "{\"cuentaId\":%d,\"importe\":5,\"fecha\":\"2026-01-11\"}".formatted(cuenta);
    }

    private static String brokerJson() {
        return "{\"nombreCuenta\":\"Broker\",\"saldoInicial\":500,\"tipo\":\"INVERSION\",\"plataforma\":\"BROKER\"}";
    }

    private static String movimientoJson(String tipo, long categoria) {
        return """
                {"tipoMovimiento":"%s","categoriaId":%d,"importe":20,"descripcion":"x","fecha":"2026-01-10"}"""
                .formatted(tipo, categoria);
    }

    private static String transferenciaJson(long destino) {
        return """
                {"tipoMovimiento":"TRANSFERENCIA","cuentaDestinoId":%d,"importe":20,"fecha":"2026-01-10"}"""
                .formatted(destino);
    }

    private static String deudaJson() {
        return """
                {"nombreDeuda":"Coche","importe":5000,"acreedor":"Banco","frecuencia":"MENSUAL","cuota":100,
                 "fechaVencimiento":"2090-01-01"}""";
    }

    private static String pagoJson(long cuenta, long categoria) {
        return "{\"cuentaId\":%d,\"categoriaId\":%d,\"importe\":10,\"fecha\":\"2026-01-10\"}".formatted(cuenta, categoria);
    }

    private static String recurrenteJson(long categoria) {
        return """
                {"nombre":"Luz","categoriaId":%d,"tipoPago":"RECURRENTE","frecuencia":"MENSUAL",
                 "fechaPrimerPago":"2026-01-01","importeInicial":50}""".formatted(categoria);
    }

    private static String presupuestoJson(long categoria) {
        return """
                {"nombre":"Enero","periodo":"MENSUAL","anio":2026,"mes":1,"cantidadBase":300,
                 "descontarGastosFijos":false,"partidas":[{"categoriaId":%d,"importe":100}]}""".formatted(categoria);
    }

    private static String posicionJson(long categoria, long cuenta) {
        return """
                {"categoriaId":%d,"nombre":"Mundo","capitalAportado":100,"capitalTotal":120,"cuentaId":%d}"""
                .formatted(categoria, cuenta);
    }

    private static String retiradaJson(Long posicion, long destino) {
        return "{\"inversionId\":%s,\"cuentaDestinoId\":%d,\"importe\":10,\"fecha\":\"2026-01-10\"}"
                .formatted(posicion, destino);
    }
}
