package com.udla.estrategiapruebas.transacciones;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Ejercicio B (parte 2) · Migracion de las pruebas a PostgreSQL real.
 *
 * - @AutoConfigureTestDatabase(replace = NONE): no reemplazar por H2.
 * - @ServiceConnection: Spring Boot toma URL/usuario/clave del contenedor.
 * - Flyway aplica V1__crear_tabla_transactions.sql sobre Postgres y
 *   Hibernate valida el esquema (ddl-auto=validate).
 * - disabledWithoutDocker: si la maquina no tiene Docker, la clase se omite
 *   en lugar de fallar.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class TransactionRepositoryPostgresTest extends TransactionRepositoryScenarios {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    DataSource dataSource;

    @Test
    void realmenteCorreSobrePostgres() throws Exception {
        try (var conexion = dataSource.getConnection()) {
            assertThat(conexion.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }
    }
}
