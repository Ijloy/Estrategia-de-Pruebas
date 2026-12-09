package com.udla.estrategiapruebas.transacciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Ejercicio B · Escenarios de integracion del repositorio.
 *
 * Los mismos casos se ejecutan dos veces:
 *  - TransactionRepositoryH2Test        → H2 en memoria (rapido, sin Docker)
 *  - TransactionRepositoryPostgresTest  → PostgreSQL real con Testcontainers
 * Asi se demuestra que la migracion a Postgres no cambia el comportamiento.
 */
abstract class TransactionRepositoryScenarios {

    // Datos fijos: tres transacciones el 1 de diciembre, una justo en medianoche del 2,
    // una el 2 al mediodia y una de otra cuenta.
    static final LocalDateTime DIC_01_00H = LocalDateTime.of(2026, 12, 1, 0, 0, 0);
    static final LocalDateTime DIC_01_10H = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
    static final LocalDateTime DIC_01_23H = LocalDateTime.of(2026, 12, 1, 23, 59, 59);
    static final LocalDateTime DIC_02_00H = LocalDateTime.of(2026, 12, 2, 0, 0, 0);
    static final LocalDateTime DIC_02_12H = LocalDateTime.of(2026, 12, 2, 12, 0, 0);
    static final LocalDateTime DIC_03_00H = LocalDateTime.of(2026, 12, 3, 0, 0, 0);

    @Autowired
    TransactionRepository repository;

    @BeforeEach
    void cargarDatos() {
        repository.deleteAll();
        // Se insertan desordenadas para comprobar el ORDER BY
        repository.saveAllAndFlush(List.of(
                new Transaction("CTA-1", new BigDecimal("50.00"), DIC_02_12H),
                new Transaction("CTA-1", new BigDecimal("100.00"), DIC_01_00H),
                new Transaction("CTA-1", new BigDecimal("20.50"), DIC_01_23H),
                new Transaction("CTA-1", new BigDecimal("10.25"), DIC_01_10H),
                new Transaction("CTA-1", new BigDecimal("5.00"), DIC_02_00H),
                new Transaction("CTA-2", new BigDecimal("999.99"), DIC_01_10H)));
    }

    @Test
    void guardaYGeneraId() {
        Transaction guardada = repository.save(
                new Transaction("CTA-3", new BigDecimal("1.10"), DIC_03_00H));

        assertThat(guardada.getId()).isNotNull();
        assertThat(repository.findById(guardada.getId())).isPresent();
    }

    @Test
    void betweenIncluyeAmbosExtremos() {
        List<Transaction> resultado =
                repository.findByCreatedAtBetweenOrderByCreatedAtAsc(DIC_01_00H, DIC_02_00H);

        assertThat(resultado)
                .extracting(Transaction::getCreatedAt)
                .containsExactly(DIC_01_00H, DIC_01_10H, DIC_01_10H, DIC_01_23H, DIC_02_00H);
    }

    @Test
    void resultadosOrdenadosPorFecha() {
        List<Transaction> resultado =
                repository.findByCreatedAtBetweenOrderByCreatedAtAsc(DIC_01_00H, DIC_03_00H);

        assertThat(resultado)
                .extracting(Transaction::getCreatedAt)
                .isSortedAccordingTo(LocalDateTime::compareTo);
        assertThat(resultado).hasSize(6);
    }

    @Test
    void filtraPorCuentaYRango() {
        List<Transaction> resultado = repository
                .findByAccountIdAndCreatedAtBetweenOrderByCreatedAtAsc("CTA-2", DIC_01_00H, DIC_03_00H);

        assertThat(resultado).singleElement()
                .satisfies(t -> assertThat(t.getAmount()).isEqualByComparingTo("999.99"));
    }

    @Test
    void periodoSemiabiertoExcluyeElLimiteSuperior() {
        // Un "dia" = [01-dic 00:00, 02-dic 00:00): la transaccion de medianoche del 2 NO entra
        List<Transaction> dia1 = repository.buscarEnPeriodo(DIC_01_00H, DIC_02_00H);
        List<Transaction> dia2 = repository.buscarEnPeriodo(DIC_02_00H, DIC_03_00H);

        assertThat(dia1).extracting(Transaction::getCreatedAt).doesNotContain(DIC_02_00H).hasSize(4);
        assertThat(dia2).extracting(Transaction::getCreatedAt).containsExactly(DIC_02_00H, DIC_02_12H);
        // Ninguna transaccion se cuenta dos veces
        assertThat(dia1.size() + dia2.size()).isEqualTo(6);
    }

    @Test
    void rangoSinResultados() {
        LocalDateTime enero = LocalDateTime.of(2027, 1, 1, 0, 0);

        assertThat(repository.findByCreatedAtBetweenOrderByCreatedAtAsc(enero, enero.plusDays(1))).isEmpty();
    }

    @Test
    void rangoInvertidoDevuelveVacio() {
        assertThat(repository.findByCreatedAtBetweenOrderByCreatedAtAsc(DIC_03_00H, DIC_01_00H)).isEmpty();
    }

    @Test
    void sumaPorCuentaEnPeriodo() {
        // CTA-1 el 1 de diciembre: 100.00 + 10.25 + 20.50 = 130.75
        assertThat(repository.totalPorCuentaEnPeriodo("CTA-1", DIC_01_00H, DIC_02_00H))
                .isEqualByComparingTo("130.75");
        // CTA-1 el 2 de diciembre: 5.00 + 50.00 = 55.00
        assertThat(repository.totalPorCuentaEnPeriodo("CTA-1", DIC_02_00H, DIC_03_00H))
                .isEqualByComparingTo("55.00");
    }

    @Test
    void sumaSinMovimientosEsCero() {
        assertThat(repository.totalPorCuentaEnPeriodo("CTA-NO-EXISTE", DIC_01_00H, DIC_03_00H))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void conservaLosDecimalesDelMonto() {
        Transaction t = repository.saveAndFlush(new Transaction("CTA-4", new BigDecimal("12345.67"), DIC_03_00H));

        assertThat(repository.findById(t.getId()).orElseThrow().getAmount())
                .isEqualByComparingTo("12345.67");
    }
}
