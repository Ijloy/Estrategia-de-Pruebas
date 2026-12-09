package com.udla.estrategiapruebas.pagos;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.http.Fault;
import com.udla.estrategiapruebas.pagos.PaymentClient.AuthorizationRequest;
import com.udla.estrategiapruebas.pagos.PaymentClient.AuthorizationResponse;
import com.udla.estrategiapruebas.pagos.PaymentClient.PaymentRejectedException;
import com.udla.estrategiapruebas.pagos.PaymentClient.PaymentUnavailableException;

/**
 * Ejercicio C (parte 2) · Simular la API de pagos con WireMock.
 *
 * Pact cubre "lo que acordamos" con el proveedor; WireMock cubre los caminos que
 * un contrato no suele incluir: errores 5xx, lentitud, cortes de conexion y
 * respuestas mal formadas, verificando que el cliente reacciona bien.
 */
class PaymentClientWireMockTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final AuthorizationRequest SOLICITUD =
            new AuthorizationRequest("ORD-1001", new BigDecimal("150.75"), "USD", "tok_visa");

    private PaymentClient cliente;

    @BeforeEach
    void setUp() {
        cliente = PaymentClient.create(api.baseUrl(), Duration.ofMillis(500));
    }

    @Test
    void pagoAprobadoYRequestCorrecto() {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(matchingJsonPath("$.orderId", equalTo("ORD-1001")))
                .willReturn(okJson("""
                        {"authorizationId":"AUTH-123","status":"APPROVED"}""")));

        AuthorizationResponse respuesta = cliente.autorizar(SOLICITUD);

        assertThat(respuesta.aprobada()).isTrue();
        assertThat(respuesta.authorizationId()).isEqualTo("AUTH-123");
        // Se verifica el cuerpo exacto que envio el cliente
        api.verify(1, postRequestedFor(urlEqualTo("/payments/authorize"))
                .withRequestBody(equalToJson("""
                        {"orderId":"ORD-1001","amount":150.75,"currency":"USD","cardToken":"tok_visa"}""")));
    }

    @Test
    void pagoDeclinado() {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(okJson("""
                        {"authorizationId":"AUTH-456","status":"DECLINED"}""")));

        assertThat(cliente.autorizar(SOLICITUD).aprobada()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 402, 422})
    void errores4xxSonRechazos(int status) {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(aResponse().withStatus(status)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":\"rechazado\"}")));

        assertThatThrownBy(() -> cliente.autorizar(SOLICITUD))
                .isInstanceOf(PaymentRejectedException.class)
                .hasMessageContaining(String.valueOf(status));
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 502, 503})
    void errores5xxSonIndisponibilidad(int status) {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(aResponse().withStatus(status)));

        assertThatThrownBy(() -> cliente.autorizar(SOLICITUD))
                .isInstanceOf(PaymentUnavailableException.class);
    }

    @Test
    void respuestaLentaProvocaTimeout() {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(okJson("""
                        {"authorizationId":"AUTH-123","status":"APPROVED"}""")
                        .withFixedDelay(2_000))); // el cliente espera maximo 500 ms

        assertThatThrownBy(() -> cliente.autorizar(SOLICITUD))
                .isInstanceOf(PaymentUnavailableException.class);
    }

    @Test
    void conexionCortadaEsIndisponibilidad() {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThatThrownBy(() -> cliente.autorizar(SOLICITUD))
                .isInstanceOf(PaymentUnavailableException.class);
    }

    @Test
    void respuestaSinStatusEsIndisponibilidad() {
        api.stubFor(post(urlEqualTo("/payments/authorize"))
                .willReturn(okJson("{}")));

        assertThatThrownBy(() -> cliente.autorizar(SOLICITUD))
                .isInstanceOf(PaymentUnavailableException.class);
    }
}
