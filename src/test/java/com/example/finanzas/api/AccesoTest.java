package com.example.finanzas.api;

import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.RoleEnum;
import com.example.finanzas.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Entrar, salir, cambiar la contraseña y lo que se rechaza. */
class AccesoTest extends ApiTestBase {

    private static final String NUEVA = "perro azul martes";

    @Autowired
    UserRepository userRepository;

    @Test
    void entraConSuContrasenaYNoConOtra() throws Exception {
        Sesion ana = registrar("ana");

        Respuesta mal = entrar(ana.usuario(), "otra cosa distinta");
        assertThat(mal.estado()).isEqualTo(401);
        assertThat(mal.cookieSesion()).isNull();

        Respuesta bien = entrar(ana.usuario(), CONTRASENA);
        assertThat(bien.estado()).isEqualTo(200);
        assertThat(get(new Sesion(ana.usuario(), bien.cookieSesion()), "/api/user/me").<String>dato("$.username"))
                .isEqualTo(ana.usuario());
    }

    @Test
    void elTokenSoloViajaEnUnaCookieQueElJavascriptNoLee() throws Exception {
        Sesion ana = registrar("ana");
        MockHttpServletResponse r = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "cookie-httponly")
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(ana.usuario(), CONTRASENA)))
                .andReturn().getResponse();
        assertThat(r.getCookie("ACCESS_TOKEN").isHttpOnly()).isTrue();
        assertThat(r.getContentAsString()).doesNotContain(r.getCookie("ACCESS_TOKEN").getValue());
    }

    @Test
    void cambiarLaContrasenaCierraLasDemasSesionesYConservaLaActual() throws Exception {
        Sesion movil = registrar("ana");
        Sesion portatil = new Sesion(movil.usuario(), entrar(movil.usuario(), CONTRASENA).cookieSesion());

        Respuesta cambio = cambiar(portatil, CONTRASENA, NUEVA);
        assertThat(cambio.estado()).as(cambio.cuerpo()).isEqualTo(204);

        assertThat(get(movil, "/api/user/me").estado()).isEqualTo(401);
        assertThat(get(portatil, "/api/user/me").estado()).isEqualTo(401);
        assertThat(get(new Sesion(movil.usuario(), cambio.cookieSesion()), "/api/user/me").estado()).isEqualTo(200);

        assertThat(entrar(movil.usuario(), CONTRASENA).estado()).isEqualTo(401);
        assertThat(entrar(movil.usuario(), NUEVA).estado()).isEqualTo(200);
    }

    @Test
    void noSePuedeProbarLaContrasenaActualSinLimite() throws Exception {
        Sesion ana = registrar("ana");
        for (int i = 0; i < 5; i++) {
            assertThat(cambiar(ana, "prueba numero " + i, NUEVA).estado()).isEqualTo(400);
        }
        // Ni acertando: hay que esperar.
        assertThat(cambiar(ana, CONTRASENA, NUEVA).estado()).isEqualTo(429);
        assertThat(entrar(ana.usuario(), CONTRASENA).estado()).isEqualTo(429);
    }

    @Test
    void rechazaContrasenasNuevasFlojasSinTocarLaActual() throws Exception {
        Sesion ana = registrar("ana");
        for (String floja : new String[]{"corta", "1234567890", "aaaaaaaaaaaa", ana.usuario() + "1"}) {
            assertThat(cambiar(ana, CONTRASENA, floja).estado()).as(floja).isEqualTo(400);
        }
        assertThat(entrar(ana.usuario(), CONTRASENA).estado()).isEqualTo(200);
    }

    @Test
    void cambiarElNombreMantieneLaSesionYElNombreLibreNoHeredaLaVieja() throws Exception {
        Sesion ana = registrar("ana");
        String nuevo = "x" + ana.usuario();
        Respuesta r = enviar(ana, HttpMethod.PUT, "/api/user/me", "{\"username\":\"%s\"}".formatted(nuevo));
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        assertThat(get(new Sesion(nuevo, r.cookieSesion()), "/api/user/me").estado()).isEqualTo(200);

        // Otra persona se queda el nombre antiguo: la cookie vieja de Ana no puede abrir su cuenta.
        assertThat(enviar(null, HttpMethod.POST, "/api/auth/register", """
                {"username":"%s","password":"%s","invitationCode":"%s"}
                """.formatted(ana.usuario(), CONTRASENA, BaseDeDatosDePrueba.INVITACION)).estado()).isEqualTo(201);
        assertThat(get(ana, "/api/user/me").estado()).isEqualTo(401);
    }

    @Test
    void sinInvitacionNoHayRegistro() throws Exception {
        assertThat(enviar(null, HttpMethod.POST, "/api/auth/register",
                "{\"username\":\"intruso\",\"password\":\"%s\"}".formatted(CONTRASENA)).estado()).isEqualTo(403);
        assertThat(userRepository.existsByUsername("intruso")).isFalse();
    }

    @Test
    void sinTokenCsrfNoSeEscribe() throws Exception {
        Sesion ana = registrar("ana");
        Respuesta r = ejecutar(post("/api/cuenta")
                .cookie(new jakarta.servlet.http.Cookie("ACCESS_TOKEN", ana.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombreCuenta\":\"Colada\",\"saldoInicial\":1}"));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(get(ana, "/api/cuenta").cuerpo()).isEqualTo("[]");
    }

    @Test
    void limitaLosIntentosPorIp() throws Exception {
        int ultimo = 0;
        for (int i = 0; i < 11; i++) {
            ultimo = ejecutar(post("/api/auth/login")
                    .header("X-Forwarded-For", "203.0.113.7")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"nadie\",\"password\":\"nada\"}")).estado();
        }
        assertThat(ultimo).isEqualTo(429);
    }

    @Test
    void soloElAdministradorVeLasIncidencias() throws Exception {
        Sesion ana = registrar("ana");
        long id = crear(ana, "/api/feedback", "{\"categoria\":\"MEJORA\",\"mensaje\":\"hola\"}");
        String ruta = "/api/feedback/" + id + "/estado";
        String resuelta = "{\"estado\":\"RESUELTA\"}";
        assertThat(get(ana, "/api/feedback").estado()).isEqualTo(403);
        assertThat(enviar(ana, HttpMethod.PATCH, ruta, resuelta).estado()).isEqualTo(403);

        Sesion jefa = administradora();
        assertThat(get(jefa, "/api/feedback").estado()).isEqualTo(200);
        assertThat(enviar(jefa, HttpMethod.PATCH, ruta, resuelta).estado()).isEqualTo(200);
    }

    @Test
    void laAdministradoraDaUnaContrasenaTemporalAQuienLaOlvida() throws Exception {
        Sesion ana = registrar("ana");
        Sesion jefa = administradora();
        for (int i = 0; i < 5; i++) {
            entrar(ana.usuario(), "no me acuerdo " + i);
        }
        assertThat(entrar(ana.usuario(), CONTRASENA).estado()).isEqualTo(429);

        Respuesta r = temporal(jefa, ana, CONTRASENA);
        assertThat(r.estado()).as(r.cuerpo()).isEqualTo(200);
        String temporal = r.dato("$.contrasena");
        assertThat(temporal).matches("[a-z2-9]{4}-[a-z2-9]{4}-[a-z2-9]{4}");

        assertThat(get(ana, "/api/user/me").estado()).isEqualTo(401);
        assertThat(entrar(ana.usuario(), CONTRASENA).estado()).isEqualTo(401);
        Respuesta entra = entrar(ana.usuario(), temporal);
        assertThat(entra.estado()).isEqualTo(200);
        assertThat(cambiar(new Sesion(ana.usuario(), entra.cookieSesion()), temporal, NUEVA).estado()).isEqualTo(204);
    }

    @Test
    void laContrasenaTemporalPideSerAdministradoraYSuContrasena() throws Exception {
        Sesion ana = registrar("ana");
        Sesion luis = registrar("luis");
        assertThat(get(luis, "/api/admin/usuarios").estado()).isEqualTo(403);
        assertThat(temporal(luis, ana, CONTRASENA).estado()).isEqualTo(403);

        Sesion jefa = administradora();
        assertThat(temporal(jefa, ana, "no es la suya").estado()).isEqualTo(400);
        assertThat(temporal(jefa, jefa, CONTRASENA).estado()).isEqualTo(400);
        assertThat(entrar(ana.usuario(), CONTRASENA).estado()).isEqualTo(200);
        assertThat(get(jefa, "/api/admin/usuarios").cuerpo())
                .contains(ana.usuario()).doesNotContain("password").doesNotContain("$2a$");
    }

    private Sesion administradora() throws Exception {
        Sesion jefa = registrar("jefa");
        UserEntity user = userRepository.findByUsername(jefa.usuario()).orElseThrow();
        user.setRole(RoleEnum.ROLE_ADMIN);
        userRepository.save(user);
        return jefa;
    }

    private Respuesta temporal(Sesion quien, Sesion para, String contrasena) throws Exception {
        String id = userRepository.findByUsername(para.usuario()).orElseThrow().getId().toString();
        return enviar(quien, HttpMethod.POST, "/api/admin/usuarios/" + id + "/contrasena-temporal",
                "{\"contrasenaAdmin\":\"%s\"}".formatted(contrasena));
    }

    private Respuesta cambiar(Sesion sesion, String actual, String nueva) throws Exception {
        return enviar(sesion, HttpMethod.PUT, "/api/user/me/password",
                "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(actual, nueva));
    }
}
