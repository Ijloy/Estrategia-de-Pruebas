package com.udla.estrategiapruebas.comisiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Ejercicio A · Pruebas unitarias de CommissionService (JUnit 5 + Mockito).
 *
 * Se usan valores en las fronteras de cada tramo (justo antes, en el limite y
 * justo despues) y casos de redondeo donde HALF_UP da un resultado distinto a
 * HALF_EVEN, HALF_DOWN, DOWN o UP, para que PIT no deje mutantes vivos.
 */
@ExtendWith(MockitoExtension.class)
class CommissionServiceTest {

    @Mock
    private CommissionLedger ledger;

    private CommissionService service;

    @BeforeEach
    void setUp() {
        service = new CommissionService(ledger);
    }

    @Nested
    @DisplayName("Limites de los tramos")
    class Limites {

        @ParameterizedTest(name = "monto {0} -> comision {1}")
        @CsvSource({
                // Tramo 1: hasta 1.000,00 incluido -> 1 %
                "0.00,      0.00",
                "0.01,      0.00",
                "100.00,    1.00",
                "999.99,    10.00",   // 9.9999
                "1000.00,   10.00",   // limite superior incluido en el tramo 1
                // Tramo 2: mas de 1.000,00 hasta 5.000,00 incluido -> 1,5 %
                "1000.01,   15.00",   // 15.00015
                "2000.00,   30.00",
                "4999.99,   75.00",   // 74.99985
                "5000.00,   75.00",   // limite superior incluido en el tramo 2
                // Tramo 3: mas de 5.000,00 -> 2 %
                "5000.01,   100.00",  // 100.0002
                "10000.00,  200.00"
        })
        void calculaLaComisionSegunElTramo(String monto, String esperado) {
            assertThat(service.calcular(new BigDecimal(monto)))
                    .isEqualTo(new BigDecimal(esperado)); // isEqualTo valida tambien la escala (2)
        }

        @Test
        @DisplayName("El limite se compara por valor, no por escala (1000 == 1000.00)")
        void limiteSinDecimales() {
            assertThat(service.calcular(new BigDecimal("1000"))).isEqualTo(new BigDecimal("10.00"));
            assertThat(service.calcular(new BigDecimal("5000"))).isEqualTo(new BigDecimal("75.00"));
        }

        @Test
        @DisplayName("La tasa cambia exactamente en cada limite")
        void tasaPorTramo() {
            assertThat(service.tasaPara(new BigDecimal("1000.00"))).isEqualByComparingTo("0.01");
            assertThat(service.tasaPara(new BigDecimal("1000.01"))).isEqualByComparingTo("0.015");
            assertThat(service.tasaPara(new BigDecimal("5000.00"))).isEqualByComparingTo("0.015");
            assertThat(service.tasaPara(new BigDecimal("5000.01"))).isEqualByComparingTo("0.02");
        }
    }

    @Nested
    @DisplayName("Redondeo a 2 decimales HALF_UP")
    class Redondeo {

        @ParameterizedTest(name = "monto {0} -> comision {1}")
        @CsvSource({
                "0.50,     0.01",   // 0.005   -> HALF_UP 0.01 (HALF_EVEN/HALF_DOWN/DOWN darian 0.00)
                "1.50,     0.02",   // 0.015   -> HALF_UP 0.02
                "2.50,     0.03",   // 0.025   -> HALF_UP 0.03 (HALF_EVEN daria 0.02)
                "0.49,     0.00",   // 0.0049  -> HALF_UP 0.00 (UP/CEILING darian 0.01)
                "1003.00,  15.05",  // 15.045  -> HALF_UP 15.05 (HALF_EVEN daria 15.04)
                "1001.00,  15.02",  // 15.015
                "1000.10,  15.00",  // 15.0015
                "5000.25,  100.01", // 100.005 -> HALF_UP 100.01
                "5000.75,  100.02"  // 100.015
        })
        void redondeaHalfUp(String monto, String esperado) {
            assertThat(service.calcular(new BigDecimal(monto))).isEqualTo(new BigDecimal(esperado));
        }

        @Test
        @DisplayName("Montos con mas de 2 decimales tambien se redondean al final")
        void montoConMuchosDecimales() {
            // 123.456 * 1 % = 1.23456 -> 1.23
            assertThat(service.calcular(new BigDecimal("123.456"))).isEqualTo(new BigDecimal("1.23"));
            // 123.5 * 1 % = 1.235 -> 1.24
            assertThat(service.calcular(new BigDecimal("123.5"))).isEqualTo(new BigDecimal("1.24"));
        }

        @Test
        @DisplayName("El resultado siempre tiene escala 2")
        void escalaDos() {
            assertThat(service.calcular(new BigDecimal("10000")).scale()).isEqualTo(2);
            assertThat(service.calcular(BigDecimal.ZERO).scale()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Entradas invalidas")
    class EntradasInvalidas {

        @ParameterizedTest
        @ValueSource(strings = {"-0.01", "-1", "-1000.00", "-5000.01"})
        void montoNegativoLanzaError(String monto) {
            assertThatThrownBy(() -> service.calcular(new BigDecimal(monto)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("negativo");
        }

        @Test
        void montoNuloLanzaError() {
            assertThatThrownBy(() -> service.calcular(null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("obligatorio");
        }

        @Test
        void ledgerNuloEnConstructor() {
            assertThatThrownBy(() -> new CommissionService(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("Interaccion con el ledger (Mockito)")
    class Registro {

        @Test
        void registraLaComisionCalculada() {
            BigDecimal resultado = service.calcularYRegistrar("V-01", new BigDecimal("2000.00"));

            ArgumentCaptor<BigDecimal> comision = ArgumentCaptor.forClass(BigDecimal.class);
            verify(ledger).registrar(org.mockito.ArgumentMatchers.eq("V-01"),
                    org.mockito.ArgumentMatchers.eq(new BigDecimal("2000.00")),
                    comision.capture());
            verifyNoMoreInteractions(ledger);

            assertThat(resultado).isEqualTo(new BigDecimal("30.00"));
            assertThat(comision.getValue()).isEqualTo(resultado);
        }

        @Test
        void noRegistraSiElMontoEsNegativo() {
            assertThatThrownBy(() -> service.calcularYRegistrar("V-01", new BigDecimal("-5")))
                    .isInstanceOf(IllegalArgumentException.class);

            verify(ledger, never()).registrar(anyString(), any(), any());
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   "})
        void vendedorInvalidoNoTocaElLedger(String vendedor) {
            assertThatThrownBy(() -> service.calcularYRegistrar(vendedor, new BigDecimal("10")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("vendedor");

            verifyNoInteractions(ledger);
        }
    }
}
