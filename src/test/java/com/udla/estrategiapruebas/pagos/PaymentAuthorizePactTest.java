package com.udla.estrategiapruebas.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.udla.estrategiapruebas.pagos.PaymentClient.AuthorizationRequest;
import com.udla.estrategiapruebas.pagos.PaymentClient.AuthorizationResponse;
import com.udla.estrategiapruebas.pagos.PaymentClient.PaymentRejectedException;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;

/**
 * Ejercicio C (parte 1) · Contrato Pact (lado consumidor) para POST /payments/authorize.
 *
 * Cada metodo @Pact define una interaccion (estado del proveedor + request + response).
 * Pact levanta un mock server con esas interacciones, el PaymentClient real lo llama y,
 * si todo coincide, se genera el contrato en target/pacts/commission-app-payments-provider.json.
 * Ese archivo es el que el proveedor verifica en su propio pipeline.
 */
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "payments-provider", pactVersion = PactSpecVersion.V3)
class PaymentAuthorizePactTest {

    private static final Map<String, String> JSON = Map.of("Content-Type", "application/json");

    // ---------- Definicion del contrato ----------

    @Pact(consumer = "commission-app")
    public RequestResponsePact autorizacionAprobada(PactDslWithProvider builder) {
        return builder
                .given("la tarjeta tok_visa tiene fondos suficientes")
                .uponReceiving("una solicitud de autorizacion valida")
                    .path("/payments/authorize")
                    .method("POST")
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("orderId", "ORD-1001")
                            .decimalType("amount", new BigDecimal("150.75"))
                            .stringMatcher("currency", "[A-Z]{3}", "USD")
                            .stringType("cardToken", "tok_visa"))
                .willRespondWith()
                    .status(200)
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("authorizationId", "AUTH-123")
                            .stringValue("status", "APPROVED"))
                .toPact();
    }

    @Pact(consumer = "commission-app")
    public RequestResponsePact autorizacionDeclinada(PactDslWithProvider builder) {
        return builder
                .given("la tarjeta tok_sin_fondos no tiene fondos")
                .uponReceiving("una solicitud con una tarjeta sin fondos")
                    .path("/payments/authorize")
                    .method("POST")
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("orderId", "ORD-1002")
                            .decimalType("amount", new BigDecimal("9999.99"))
                            .stringMatcher("currency", "[A-Z]{3}", "USD")
                            .stringValue("cardToken", "tok_sin_fondos"))
                .willRespondWith()
                    .status(200)
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("authorizationId", "AUTH-456")
                            .stringValue("status", "DECLINED"))
                .toPact();
    }

    @Pact(consumer = "commission-app")
    public RequestResponsePact solicitudInvalida(PactDslWithProvider builder) {
        return builder
                .uponReceiving("una solicitud con monto negativo")
                    .path("/payments/authorize")
                    .method("POST")
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("orderId", "ORD-1003")
                            .decimalType("amount", new BigDecimal("-10.50"))
                            .stringMatcher("currency", "[A-Z]{3}", "USD")
                            .stringType("cardToken", "tok_visa"))
                .willRespondWith()
                    .status(422)
                    .headers(JSON)
                    .body(new PactDslJsonBody()
                            .stringType("error", "amount must be positive"))
                .toPact();
    }

    // ---------- Pruebas del consumidor contra el mock de Pact ----------

    private PaymentClient cliente(MockServer mockServer) {
        return PaymentClient.create(mockServer.getUrl(), Duration.ofSeconds(5));
    }

    @Test
    @PactTestFor(pactMethod = "autorizacionAprobada")
    void autorizaUnPago(MockServer mockServer) {
        AuthorizationResponse respuesta = cliente(mockServer).autorizar(
                new AuthorizationRequest("ORD-1001", new BigDecimal("150.75"), "USD", "tok_visa"));

        assertThat(respuesta.aprobada()).isTrue();
        assertThat(respuesta.authorizationId()).isNotBlank();
    }

    @Test
    @PactTestFor(pactMethod = "autorizacionDeclinada")
    void pagoDeclinado(MockServer mockServer) {
        AuthorizationResponse respuesta = cliente(mockServer).autorizar(
                new AuthorizationRequest("ORD-1002", new BigDecimal("9999.99"), "USD", "tok_sin_fondos"));

        assertThat(respuesta.aprobada()).isFalse();
        assertThat(respuesta.status()).isEqualTo("DECLINED");
    }

    @Test
    @PactTestFor(pactMethod = "solicitudInvalida")
    void solicitudInvalidaSeRechaza(MockServer mockServer) {
        assertThatThrownBy(() -> cliente(mockServer).autorizar(
                new AuthorizationRequest("ORD-1003", new BigDecimal("-10.50"), "USD", "tok_visa")))
                .isInstanceOf(PaymentRejectedException.class)
                .hasMessageContaining("422");
    }
}
