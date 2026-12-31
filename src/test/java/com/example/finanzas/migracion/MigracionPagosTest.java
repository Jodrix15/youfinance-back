package com.example.finanzas.migracion;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V17 sobre una base con datos: no cambia nada y no da por pagado ningún mes.
 * Usa una base propia (pagos_migracion_test) que borra y crea en cada ejecución.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATASOURCE_URL", matches = "jdbc:mysql://[^/]+/\\w+_test(\\?.*)?")
class MigracionPagosTest {

    private static final List<String> TABLAS = List.of("users", "cuenta", "categoria", "transaccion",
            "gasto_recurrente", "recurrente_periodo", "recurrente_precio");

    @Test
    void conservaLosDatosYNoInventaPagos() {
        String url = System.getenv("TEST_DATASOURCE_URL");
        DriverManagerDataSource base = new DriverManagerDataSource(
                url.replaceFirst("(//[^/]+/)\\w+", "$1pagos_migracion_test")
                        + (url.contains("?") ? "&" : "?") + "createDatabaseIfNotExist=true",
                System.getenv().getOrDefault("TEST_DATASOURCE_USERNAME", "root"),
                System.getenv().getOrDefault("TEST_DATASOURCE_PASSWORD", ""));
        // Con "?" vale aunque el número anterior no exista.
        Flyway antesDeV17 = Flyway.configure().dataSource(base).cleanDisabled(false).target("16?").load();
        antesDeV17.clean();
        antesDeV17.migrate();
        JdbcTemplate sql = new JdbcTemplate(base);
        for (String s : DATOS.split(";\n")) {
            sql.execute(s);
        }
        Map<String, List<Map<String, Object>>> antes = new LinkedHashMap<>();
        TABLAS.forEach(t -> antes.put(t, filas(sql, t)));

        Flyway.configure().dataSource(base).target("17").load().migrate();

        for (String tabla : TABLAS) {
            assertThat(antes.get(tabla)).as(tabla).isNotEmpty();
            assertThat(filas(sql, tabla)).as(tabla).isEqualTo(antes.get(tabla));
        }
        assertThat(sql.queryForObject("select count(*) from recurrente_pago", Integer.class)).isZero();

        // Borrar un lado quita el enlace, nunca el otro lado.
        sql.execute("insert into recurrente_pago (gasto_recurrente_id, transaccion_id, mes) values "
                + "(1, 1, '2026-01-01'), (2, 2, '2026-02-01')");
        sql.execute("delete from transaccion where id = 1");
        sql.execute("delete from recurrente_precio where gasto_recurrente_id = 2");
        sql.execute("delete from recurrente_periodo where gasto_recurrente_id = 2");
        sql.execute("delete from gasto_recurrente where id = 2");
        assertThat(sql.queryForObject("select count(*) from recurrente_pago", Integer.class)).isZero();
        assertThat(sql.queryForList("select id from gasto_recurrente", Long.class)).containsExactly(1L);
        assertThat(sql.queryForList("select id from transaccion", Long.class)).containsExactly(2L);
    }

    private static List<Map<String, Object>> filas(JdbcTemplate sql, String tabla) {
        return sql.queryForList("select * from `" + tabla + "` order by id");
    }

    /** Datos inventados. */
    private static final String DATOS = """
            insert into users (id, password, role, username) values ('u1','x','ROLE_USER','ana');
            insert into cuenta (id, nombre, tipo, saldo_inicial, user_id) values (1,'Nómina','CORRIENTE',1000,'u1');
            insert into categoria (id, nombre, tipo_movimiento, user_id) values (1,'Casa','GASTO','u1');
            insert into transaccion (id, descripcion, fecha_transaccion, importe, tipo_movimiento, categoria_id, cuenta_id, user_id) values
              (1,'Alquiler','2026-01-05',-700,'GASTO',1,1,'u1'), (2,null,'2026-02-07',-45.20,'GASTO',1,1,'u1');
            insert into gasto_recurrente (id, frecuencia, tipo_importe, is_active, nombre, tipo_pago, categoria_id, user_id) values
              (1,'MENSUAL','FIJO',1,'Alquiler','RECURRENTE',1,'u1'), (2,'MENSUAL','VARIABLE',0,'Luz','RECURRENTE',1,'u1');
            insert into recurrente_periodo (id, gasto_recurrente_id, fecha_inicio, fecha_fin) values
              (1,1,'2025-01-05',null), (2,2,'2025-01-07','2026-03-01');
            insert into recurrente_precio (id, fecha_variacion_importe, importe, gasto_recurrente_id) values
              (1,'2025-01-05',700,1), (2,'2026-02-07',45.20,2)""";
}
