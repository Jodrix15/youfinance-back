package com.example.finanzas.migracion;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** V24 sobre una base con datos: solo añade dos tablas vacías. Usa una base propia (trofeos_migracion_test). */
@EnabledIfEnvironmentVariable(named = "TEST_DATASOURCE_URL", matches = "jdbc:mysql://[^/]+/\\w+_test(\\?.*)?")
class MigracionTrofeosTest {

    @Test
    void noCambiaNadaDeLoQueHabia() {
        String url = System.getenv("TEST_DATASOURCE_URL");
        DriverManagerDataSource base = new DriverManagerDataSource(
                url.replaceFirst("(//[^/]+/)\\w+", "$1trofeos_migracion_test")
                        + (url.contains("?") ? "&" : "?") + "createDatabaseIfNotExist=true",
                System.getenv().getOrDefault("TEST_DATASOURCE_USERNAME", "root"),
                System.getenv().getOrDefault("TEST_DATASOURCE_PASSWORD", ""));
        Flyway antesDeV24 = Flyway.configure().dataSource(base).cleanDisabled(false).target("23").load();
        antesDeV24.clean();
        antesDeV24.migrate();
        JdbcTemplate sql = new JdbcTemplate(base);
        sql.execute("insert into users (id, password, role, username) values ('u1','x','ROLE_USER','ana')");
        sql.execute("insert into cuenta (id, nombre, tipo, saldo_inicial, user_id) values (1,'Banco','CORRIENTE',1000,'u1')");
        sql.execute("insert into logro_usuario (user_id, codigo, fecha_desbloqueo) values "
                + "('u1','PRIMERA_CUENTA','2026-01-05 10:00:00'), ('u1','AHORRADOR','2026-02-05 10:00:00')");
        List<String> tablas = tablas(sql);
        Map<String, Object> antes = contenido(sql, tablas);

        Flyway.configure().dataSource(base).target("24").load().migrate();

        assertThat(contenido(sql, tablas)).isEqualTo(antes);
        assertThat(tablas(sql)).hasSize(tablas.size() + 2).contains("trofeo_usuario", "rango_usuario");
        assertThat(sql.queryForObject("select count(*) from trofeo_usuario", Integer.class)).isZero();
        assertThat(sql.queryForObject("select count(*) from rango_usuario", Integer.class)).isZero();
    }

    private static List<String> tablas(JdbcTemplate sql) {
        return sql.queryForList("select table_name from information_schema.tables "
                + "where table_schema = database() and table_name <> 'flyway_schema_history'", String.class);
    }

    private static Map<String, Object> contenido(JdbcTemplate sql, List<String> tablas) {
        return tablas.stream().collect(Collectors.toMap(t -> t, t -> sql.queryForList("select * from `" + t + "`")));
    }
}
