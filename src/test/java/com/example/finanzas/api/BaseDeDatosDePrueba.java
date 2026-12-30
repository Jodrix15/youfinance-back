package com.example.finanzas.api;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test que arranca la app entera contra un MySQL de pruebas, con todas las migraciones.
 *
 * Solo se ejecuta si TEST_DATASOURCE_URL apunta a una base cuyo nombre acaba en
 * "_test"; si no, se salta. Así "mvnw test" nunca toca la base de datos real.
 * Cada test crea sus propios usuarios y no borra nada: la base es de usar y tirar.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@EnabledIfEnvironmentVariable(named = "TEST_DATASOURCE_URL", matches = "jdbc:mysql://[^/]+/\\w+_test(\\?.*)?")
@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DATASOURCE_URL}",
        "spring.datasource.username=${TEST_DATASOURCE_USERNAME:root}",
        "spring.datasource.password=${TEST_DATASOURCE_PASSWORD:}",
        "spring.jpa.show-sql=false",
        // Clave inventada, solo para tests.
        "jwt.secret=Y2xhdmUtaW52ZW50YWRhLXNvbG8tcGFyYS1sb3MtdGVzdHMtZGUteW91ZmluYW5jZQ==",
        "jwt.expiration=86400000",
        "auth.cookie.name=ACCESS_TOKEN",
        "auth.register.invitation-code=" + BaseDeDatosDePrueba.INVITACION,
        "auth.login.max-attempts=10",
        "auth.login.max-failures-per-user=5",
        "app.demo-users.enabled=false"
})
public @interface BaseDeDatosDePrueba {

    String INVITACION = "invitacion-de-pruebas";
}
