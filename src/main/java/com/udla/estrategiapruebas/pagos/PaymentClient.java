package com.udla.estrategiapruebas.pagos;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Cliente (consumidor) del proveedor de pagos: POST /payments/authorize.
 *
 * Contrato esperado:
 * <pre>
 * Request  {"orderId":"ORD-1001","amount":150.75,"currency":"USD","cardToken":"tok_visa"}
 * 200      {"authorizationId":"AUTH-123","status":"APPROVED"}   (o "DECLINED")
 * 4xx      solicitud rechazada   → PaymentRejectedException
 * 5xx / timeout                   → PaymentUnavailableException
 * </pre>
 */
public class PaymentClient {

    public static final String AUTHORIZE_PATH = "/payments/authorize";

    public record AuthorizationRequest(String orderId, BigDecimal amount, String currency, String cardToken) { }

    public record AuthorizationResponse(String authorizationId, String status) {
        public boolean aprobada() {
            return "APPROVED".equals(status);
        }
    }

    private final RestClient restClient;

    public PaymentClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /** Crea el cliente con HTTP/1.1 y tiempos de espera de conexion y lectura. */
    public static PaymentClient create(String baseUrl, Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return new PaymentClient(RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build());
    }

    public AuthorizationResponse autorizar(AuthorizationRequest solicitud) {
        try {
            AuthorizationResponse respuesta = restClient.post()
                    .uri(AUTHORIZE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(solicitud)
                    .retrieve()
                    .body(AuthorizationResponse.class);
            if (respuesta == null || respuesta.status() == null) {
                throw new PaymentUnavailableException("Respuesta vacia del proveedor de pagos", null);
            }
            return respuesta;
        } catch (HttpClientErrorException e) {
            throw new PaymentRejectedException(
                    "El proveedor rechazo la solicitud (" + e.getStatusCode().value() + ")", e);
        } catch (HttpServerErrorException | ResourceAccessException e) {
            throw new PaymentUnavailableException("Proveedor de pagos no disponible", e);
        }
    }

    public static class PaymentRejectedException extends RuntimeException {
        public PaymentRejectedException(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    public static class PaymentUnavailableException extends RuntimeException {
        public PaymentUnavailableException(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }
}
