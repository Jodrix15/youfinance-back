package com.example.finanzas.migracion;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V15 sobre una base que ya tenía datos en V14: no cambia nada de lo que había y
 * deja los valores de hoy como primer punto del historial. Usa una base propia
 * (historial_migracion_test) que borra y crea en cada ejecución.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATASOURCE_URL", matches = "jdbc:mysql://[^/]+/\\w+_test(\\?.*)?")
class MigracionHistorialTest {

    private static final List<String> TABLAS = List.of("users", "cuenta", "categoria", "transaccion", "inversion",
            "deuda", "patrimonio_snapshot");

    @Test
    void conservaLosDatosYArrancaElHistorial() {
        DriverManagerDataSource base = new DriverManagerDataSource(
                System.getenv("TEST_DATASOURCE_URL").replaceFirst("(//[^/]+/)\\w+", "$1historial_migracion_test")
                        + (System.getenv("TEST_DATASOURCE_URL").contains("?") ? "&" : "?") + "createDatabaseIfNotExist=true",
                System.getenv().getOrDefault("TEST_DATASOURCE_USERNAME", "root"),
                System.getenv().getOrDefault("TEST_DATASOURCE_PASSWORD", ""));
        Flyway hastaV14 = Flyway.configure().dataSource(base).cleanDisabled(false).target("14").load();
        hastaV14.clean();
        hastaV14.migrate();
        JdbcTemplate sql = new JdbcTemplate(base);
        for (String s : DATOS.split(";\n")) {
            sql.execute(s);
        }
        Map<String, List<String>> columnas = new LinkedHashMap<>();
        Map<String, List<Map<String, Object>>> antes = new LinkedHashMap<>();
        for (String tabla : TABLAS) {
            columnas.put(tabla, sql.queryForList("""
                    select column_name from information_schema.columns
                    where table_schema = database() and table_name = ? order by ordinal_position""", String.class, tabla));
            antes.put(tabla, filas(sql, tabla, columnas.get(tabla)));
        }

        Flyway.configure().dataSource(base).load().migrate();

        for (String tabla : TABLAS) {
            assertThat(antes.get(tabla)).as(tabla).isNotEmpty();
            assertThat(filas(sql, tabla, columnas.get(tabla))).as(tabla).isEqualTo(antes.get(tabla));
        }
        // Un valor por usuario y cuenta, con la suma de sus posiciones.
        assertThat(sql.queryForList("""
                select concat(user_id, ' ', coalesce(cuenta_id, 'sin'), ' ', valor) from inversion_valor
                where primera = 1 and fecha = current_date order by 1""", String.class))
                .containsExactly("u1 2 420.50", "u1 sin 80.00", "u2 3 10.00");
        assertThat(sql.queryForObject("select sum(valor) from inversion_valor", BigDecimal.class))
                .isEqualByComparingTo(sql.queryForObject("select sum(capital_total) from inversion", BigDecimal.class));
        assertThat(sql.queryForObject("""
                select count(*) from deuda where historial_desde = current_date and historial_incompleto = 1
                and oculta = 0 and excluida = 0 and grupo_id is null""", Integer.class)).isEqualTo(2);
        assertThat(sql.queryForObject("""
                select count(*) from cuenta where cerrada_el is null and oculta = 0 and excluida = 0""", Integer.class))
                .isEqualTo(3);
        assertThat(sql.queryForObject("select count(*) from deuda_cambio", Integer.class)).isZero();
    }

    private static List<Map<String, Object>> filas(JdbcTemplate sql, String tabla, List<String> columnas) {
        return sql.queryForList("select `" + String.join("`,`", columnas) + "` from `" + tabla + "` order by id");
    }

    /** Datos inventados. */
    private static final String DATOS = """
            insert into users (id, password, role, username) values ('u1','x','ROLE_USER','ana'), ('u2','x','ROLE_USER','luis');
            insert into cuenta (id, nombre, tipo, plataforma, saldo_inicial, user_id) values
              (1,'Nómina','CORRIENTE',null,1000,'u1'), (2,'Broker','INVERSION','BROKER',50,'u1'), (3,'Fondos','INVERSION','FONDOS',0,'u2');
            insert into categoria (id, nombre, tipo_movimiento, user_id) values
              (1,'Comida','GASTO','u1'), (2,'Fondos','INVERSION','u1'), (3,'Fondos','INVERSION','u2');
            insert into transaccion (id, descripcion, fecha_transaccion, importe, tipo_movimiento, transferencia_id, categoria_id, cuenta_id, cuenta_contrapartida_id, user_id) values
              (1,'súper','2026-01-10',-20.25,'GASTO',null,1,1,null,'u1'),
              (2,null,null,-1,'GASTO',null,1,1,null,'u1'),
              (3,'a broker','2026-02-01',-300,'TRANSFERENCIA','t1',null,1,2,'u1'),
              (4,'a broker','2026-02-01',300,'TRANSFERENCIA','t1',null,2,1,'u1');
            insert into inversion (id, nombre, capital_aportado, capital_total, categoria_id, cuenta_id, user_id) values
              (1,'Mundo',300,400.5,2,2,'u1'), (2,'Bonos',20,20,2,2,'u1'), (3,'Oro',70,80,2,null,'u1'), (4,'Mundo',10,10,3,3,'u2');
            insert into deuda (id, acreedor, cantidad_pagada, cuota, frecuencia, importe, interes, nombre, tipo, user_id) values
              (1,'Banco',400,100,'MENSUAL',1000,5,'Coche',null,'u1'), (2,'Luis',0,null,null,50,null,'Cena',null,'u2');
            insert into patrimonio_snapshot (id, actualizado_en, mes, patrimonio_neto, total_cuentas, total_deudas, total_inversiones, user_id) values
              (1,'2026-03-20 10:00:00','2026-03-01',900,1000,600,500,'u1')""";
}
