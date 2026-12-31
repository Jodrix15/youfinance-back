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
 * V20 y V21 sobre una base con datos: ninguna tabla cambia y el rendimiento se cuenta desde hoy.
 * Usa una base propia (rendimiento_migracion_test) que borra y crea en cada ejecución.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATASOURCE_URL", matches = "jdbc:mysql://[^/]+/\\w+_test(\\?.*)?")
class MigracionRendimientoTest {

    @Test
    void ningunImporteCambia() {
        String url = System.getenv("TEST_DATASOURCE_URL");
        DriverManagerDataSource base = new DriverManagerDataSource(
                url.replaceFirst("(//[^/]+/)\\w+", "$1rendimiento_migracion_test")
                        + (url.contains("?") ? "&" : "?") + "createDatabaseIfNotExist=true",
                System.getenv().getOrDefault("TEST_DATASOURCE_USERNAME", "root"),
                System.getenv().getOrDefault("TEST_DATASOURCE_PASSWORD", ""));
        Flyway antesDeV20 = Flyway.configure().dataSource(base).cleanDisabled(false).target("18").load();
        antesDeV20.clean();
        antesDeV20.migrate();
        JdbcTemplate sql = new JdbcTemplate(base);
        for (String s : DATOS.split(";\n")) {
            sql.execute(s);
        }
        Map<String, List<Map<String, Object>>> antes = new LinkedHashMap<>();
        Map<String, String> columnas = new LinkedHashMap<>();
        for (String tabla : sql.queryForList("""
                select table_name from information_schema.tables where table_schema = database()
                and table_type = 'BASE TABLE' and table_name <> 'flyway_schema_history'""", String.class)) {
            columnas.put(tabla, "`" + String.join("`,`", sql.queryForList("""
                    select column_name from information_schema.columns
                    where table_schema = database() and table_name = ? order by ordinal_position""",
                    String.class, tabla)) + "`");
            antes.put(tabla, filas(sql, columnas, tabla));
        }
        assertThat(antes.get("inversion")).hasSize(4);
        assertThat(antes.get("inversion_valor")).hasSize(3);

        Flyway.configure().dataSource(base).target("21").load().migrate();

        antes.forEach((tabla, filas) ->
                assertThat(filas(sql, columnas, tabla)).as(tabla).isEqualTo(filas));
        assertThat(sql.queryForObject("select count(*) from inversion where divisa is null", Integer.class)).isEqualTo(4);
        assertThat(sql.queryForObject("select count(*) from inversion where precio_automatico = 0", Integer.class)).isEqualTo(4);
        assertThat(sql.queryForObject("select count(*) from inversion_flujo", Integer.class)).isZero();
        assertThat(sql.queryForObject("select count(*) from users where rendimiento_desde = curdate()", Integer.class)).isEqualTo(2);
    }

    private static List<Map<String, Object>> filas(JdbcTemplate sql, Map<String, String> columnas, String tabla) {
        return sql.queryForList("select " + columnas.get(tabla) + " from `" + tabla + "` order by 1");
    }

    /** Datos inventados. */
    private static final String DATOS = """
            insert into users (id, password, role, username) values ('u1','x','ROLE_USER','ana'), ('u2','x','ROLE_USER','luis');
            insert into cuenta (id, nombre, tipo, plataforma, saldo_inicial, user_id) values
              (1,'Nómina','CORRIENTE',null,1000,'u1'), (2,'Broker','INVERSION','BROKER',50,'u1'), (3,'Fondos','INVERSION','FONDOS',0,'u2');
            insert into categoria (id, nombre, tipo_movimiento, user_id) values
              (1,'Fondos','INVERSION','u1'), (2,'Fondos','INVERSION','u2');
            insert into transaccion (id, descripcion, fecha_transaccion, importe, tipo_movimiento, categoria_id, cuenta_id, user_id) values
              (1,'Aportación a Mundo','2026-02-01',-300,'INVERSION',1,2,'u1');
            insert into inversion (id, nombre, capital_aportado, capital_total, categoria_id, cuenta_id, user_id) values
              (1,'Mundo',300,400.57,1,2,'u1'), (2,'Bonos',20,0,1,2,'u1'), (3,null,70.01,80,1,null,'u1'), (4,'Mundo',10,10,2,3,'u2');
            insert into inversion_valor (user_id, cuenta_id, fecha, valor, primera) values
              ('u1',2,'2026-05-01',380.10,1), ('u1',2,'2026-06-01',400.57,0), ('u1',null,'2026-05-01',80,1)""";
}
