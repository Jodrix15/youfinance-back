package com.example.finanzas.api;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Peticiones HTTP como las del navegador: cookie de sesión, CSRF y toda la seguridad puesta. */
@BaseDeDatosDePrueba
abstract class ApiTestBase {

    static final String CONTRASENA = "gato verde lunes";

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    record Respuesta(int estado, String cuerpo, String cookieSesion) {

        <T> T dato(String ruta) {
            return JsonPath.read(cuerpo, ruta);
        }

        long id() {
            return ((Number) dato("$.id")).longValue();
        }
    }

    record Sesion(String usuario, String token) {
    }

    /** Usuario nuevo en cada llamada, creado por el registro de verdad. */
    Sesion registrar(String nombre) throws Exception {
        String usuario = nombre + "-" + UUID.randomUUID().toString().substring(0, 12);
        Respuesta r = enviar(null, HttpMethod.POST, "/api/auth/register", """
                {"username":"%s","password":"%s","invitationCode":"%s"}
                """.formatted(usuario, CONTRASENA, BaseDeDatosDePrueba.INVITACION));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(201);
        return new Sesion(usuario, r.cookieSesion());
    }

    Respuesta entrar(String usuario, String contrasena) throws Exception {
        return enviar(null, HttpMethod.POST, "/api/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(usuario, contrasena));
    }

    Respuesta get(Sesion sesion, String ruta) throws Exception {
        return enviar(sesion, HttpMethod.GET, ruta, null);
    }

    /** Alta que tiene que salir bien; devuelve el id. */
    long crear(Sesion sesion, String ruta, String json) throws Exception {
        Respuesta r = enviar(sesion, HttpMethod.POST, ruta, json);
        assertThat(r.estado()).as(ruta + " " + r.cuerpo()).isEqualTo(201);
        return r.id();
    }

    Respuesta enviar(Sesion sesion, HttpMethod metodo, String ruta, String json) throws Exception {
        AbstractMockHttpServletRequestBuilder<?> peticion = request(metodo, ruta);
        if (json != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return enviar(sesion, peticion);
    }

    Respuesta enviar(Sesion sesion, AbstractMockHttpServletRequestBuilder<?> peticion) throws Exception {
        // Una IP distinta por petición: el límite por IP tiene su propio test.
        peticion.header("X-Forwarded-For", UUID.randomUUID().toString());
        peticion.header("X-XSRF-TOKEN", "csrf-de-prueba");
        Cookie csrf = new Cookie("XSRF-TOKEN", "csrf-de-prueba");
        if (sesion == null) {
            peticion.cookie(csrf);
        } else {
            peticion.cookie(csrf, new Cookie("ACCESS_TOKEN", sesion.token()));
        }
        return ejecutar(peticion);
    }

    /** Envía la petición tal cual, sin CSRF ni sesión. */
    Respuesta ejecutar(AbstractMockHttpServletRequestBuilder<?> peticion) throws Exception {
        MockHttpServletResponse r = mvc.perform(peticion).andReturn().getResponse();
        Cookie cookie = r.getCookie("ACCESS_TOKEN");
        return new Respuesta(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8),
                cookie == null ? null : cookie.getValue());
    }
}
