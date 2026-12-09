package com.udla.estrategiapruebas.pagos;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentConfig {

    @Bean
    PaymentClient paymentClient(@Value("${payments.base-url}") String baseUrl,
                                @Value("${payments.timeout:2s}") Duration timeout) {
        return PaymentClient.create(baseUrl, timeout);
    }
}
