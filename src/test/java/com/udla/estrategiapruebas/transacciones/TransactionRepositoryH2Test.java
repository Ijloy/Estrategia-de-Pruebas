package com.udla.estrategiapruebas.transacciones;

import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * Ejercicio B (parte 1) · @DataJpaTest con la base embebida H2.
 * Solo levanta la capa JPA (entidades, repositorios, Flyway); cada prueba
 * corre en una transaccion que se revierte al terminar.
 */
@DataJpaTest
class TransactionRepositoryH2Test extends TransactionRepositoryScenarios {
}
