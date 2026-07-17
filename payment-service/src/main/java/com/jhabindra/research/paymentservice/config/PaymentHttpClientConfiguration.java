package com.jhabindra.research.paymentservice.config;

import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentHttpClientConfiguration {

    @Bean
    public PoolingHttpClientConnectionManager fraudConnectionManager(PaymentServiceProperties properties) {
        PoolingHttpClientConnectionManager manager = new PoolingHttpClientConnectionManager();
        manager.setMaxTotal(properties.getClient().getMaxTotalConnections());
        manager.setDefaultMaxPerRoute(properties.getClient().getMaxConnectionsPerRoute());
        return manager;
    }

    @Bean
    public HttpClient fraudHttpClient(PoolingHttpClientConnectionManager fraudConnectionManager) {
        return HttpClients.custom()
                .setConnectionManager(fraudConnectionManager)
                .disableAutomaticRetries()
                .build();
    }
}
