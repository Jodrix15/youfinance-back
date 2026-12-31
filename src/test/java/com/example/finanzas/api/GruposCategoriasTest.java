package com.example.finanzas.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Grupos, orden a mano e icono de las categorías. */
class GruposCategoriasTest extends ApiTestBase {

    private Sesion ana;
    private long luz, cine, agua;

    @BeforeEach
    void datos() throws Exception {
        ana = registrar("ana");
        luz = crear(ana, "/api/categoria", "{\"nombre\":\"Luz\",\"tipo\":\"GASTO\"}");
        cine = crear(ana, "/api/categoria", "{\"nombre\":\"Cine\",\"tipo\":\"GASTO\"}");
        agua = crear(ana, "/api/categoria", "{\"nombre\":\"Agua\",\"tipo\":\"GASTO\"}");
    }

    @Test
    void lasNuevasVanAlFinalYSinGrupo() throws Exception {
        assertThat(nombres()).containsExactly("Luz", "Cine", "Agua");
        assertThat(get(ana, "/api/categoria").<List<Object>>dato("$[*].grupoId")).containsOnlyNulls();
    }

    @Test
    void ordenarGuardaGruposCategoriasYEnQueGrupoEstaCadaUna() throws Exception {
        long casa = grupo("Casa");
        long ocio = grupo("Ocio");
        assertThat(ordenar("{\"grupoId\":%d,\"categorias\":[]},{\"grupoId\":%d,\"categorias\":[%d,%d]},{\"grupoId\":null,\"categorias\":[%d]}"
                .formatted(ocio, casa, agua, luz, cine))).isEqualTo(204);

        assertThat(nombres()).containsExactly("Agua", "Luz", "Cine");
        assertThat(get(ana, "/api/categoria").<List<String>>dato("$[*].grupoNombre")).containsExactly("Casa", "Casa", null);
        assertThat(get(ana, "/api/categoria/grupos").<List<String>>dato("$[*].nombre")).containsExactly("Ocio", "Casa");
    }

    @Test
    void unOrdenIncompletoORepetidoNoCambiaNada() throws Exception {
        long casa = grupo("Casa");
        for (String mal : List.of(
                "{\"grupoId\":%d,\"categorias\":[%d,%d]}".formatted(casa, luz, cine),
                "{\"grupoId\":%d,\"categorias\":[%d,%d,%d]}".formatted(casa, luz, cine, cine),
                "{\"grupoId\":null,\"categorias\":[%d,%d,%d]}".formatted(agua, luz, cine))) {
            assertThat(ordenar(mal)).as(mal).isEqualTo(409);
        }
        assertThat(nombres()).containsExactly("Luz", "Cine", "Agua");
    }

    @Test
    void borrarUnGrupoDejaSusCategoriasSinGrupo() throws Exception {
        long casa = grupo("Casa");
        editar(luz, "Luz", casa, "lightning");
        assertThat(get(ana, "/api/categoria").<String>dato("$[0].grupoNombre")).isEqualTo("Casa");

        assertThat(enviar(ana, HttpMethod.DELETE, "/api/categoria/grupos/" + casa, null).estado()).isEqualTo(204);

        assertThat(nombres()).containsExactlyInAnyOrder("Luz", "Cine", "Agua");
        assertThat(get(ana, "/api/categoria").<List<Object>>dato("$[*].grupoId")).containsOnlyNulls();
        assertThat(get(ana, "/api/categoria").<List<String>>dato("$[?(@.nombre=='Luz')].icono")).containsExactly("lightning");
    }

    @Test
    void elGrupoEsDelMismoTipoYNoSeRepite() throws Exception {
        long casa = grupo("Casa");
        assertThat(enviar(ana, HttpMethod.POST, "/api/categoria",
                "{\"nombre\":\"Fondos\",\"tipo\":\"INVERSION\",\"grupoId\":%d}".formatted(casa)).estado()).isEqualTo(400);
        assertThat(enviar(ana, HttpMethod.POST, "/api/categoria/grupos",
                "{\"nombre\":\" casa \",\"tipo\":\"GASTO\"}").estado()).isEqualTo(409);
        crear(ana, "/api/categoria/grupos", "{\"nombre\":\"Casa\",\"tipo\":\"INGRESO\"}");
        assertThat(enviar(ana, HttpMethod.PUT, "/api/categoria/grupos/" + casa,
                "{\"nombre\":\"Hogar\",\"tipo\":\"GASTO\"}").<String>dato("$.nombre")).isEqualTo("Hogar");
    }

    @Test
    void elIconoEsUnaClaveNoCualquierTexto() throws Exception {
        assertThat(editar(luz, "Luz", null, "<svg>").estado()).isEqualTo(400);
        assertThat(editar(luz, "Luz", null, "lightning").<String>dato("$.icono")).isEqualTo("lightning");
    }

    private List<String> nombres() throws Exception {
        return get(ana, "/api/categoria").dato("$[*].nombre");
    }

    private long grupo(String nombre) throws Exception {
        return crear(ana, "/api/categoria/grupos", "{\"nombre\":\"%s\",\"tipo\":\"GASTO\"}".formatted(nombre));
    }

    private int ordenar(String grupos) throws Exception {
        return enviar(ana, HttpMethod.PUT, "/api/categoria/orden",
                "{\"tipo\":\"GASTO\",\"grupos\":[%s]}".formatted(grupos)).estado();
    }

    private Respuesta editar(long id, String nombre, Long grupo, String icono) throws Exception {
        return enviar(ana, HttpMethod.PUT, "/api/categoria/" + id,
                "{\"nombre\":\"%s\",\"tipo\":\"GASTO\",\"grupoId\":%s,\"icono\":\"%s\"}".formatted(nombre, grupo, icono));
    }
}
