package com.jhabindra.research.paymentservice.fraud;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.resilience.ResilienceComponents;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FraudClientClassificationTest {

    @Test
    void connectionRefusalIsClassifiedSeparately() throws Exception {
        int unusedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }

        PaymentServiceProperties properties = new PaymentServiceProperties();
        properties.getFraud().setBaseUrl("http://localhost:" + unusedPort);
        properties.getClient().setConnectTimeout(java.time.Duration.ofMillis(100));
        properties.getClient().setResponseTimeout(java.time.Duration.ofMillis(100));
        PoolingHttpClientConnectionManager manager = new PoolingHttpClientConnectionManager();
        manager.setMaxTotal(1);
        manager.setDefaultMaxPerRoute(1);
        HttpClient httpClient = HttpClients.custom()
                .setConnectionManager(manager)
                .disableAutomaticRetries()
                .build();
        PaymentMetrics metrics = new PaymentMetrics(
                new SimpleMeterRegistry(), manager, new ResilienceComponents(properties));
        FraudClient client = new FraudClient(httpClient, new ObjectMapper(), properties, metrics);

        FraudCheckRequest request = new FraudCheckRequest(
                "pay-1", "a-1", new BigDecimal("25.00"), "USD", "m-1", "req-1", "run-1");

        assertThatThrownBy(() -> client.check(request, true, new AtomicInteger()))
                .isInstanceOf(FraudClientException.class)
                .extracting(ex -> ((FraudClientException) ex).category())
                .isEqualTo(ErrorCategory.CONNECTION_REFUSED);
        assertThat(manager.getTotalStats().getLeased()).isZero();
    }

    @Test
    void connectionAcquisitionTimeoutIsClassifiedSeparately() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        ExecutorService serverExecutor = Executors.newCachedThreadPool();
        server.setExecutor(serverExecutor);
        server.createContext("/fraud/check", this::slowApprove);
        server.start();

        ExecutorService clientExecutor = Executors.newFixedThreadPool(2);
        try {
            PaymentServiceProperties properties = new PaymentServiceProperties();
            properties.getFraud().setBaseUrl("http://localhost:" + server.getAddress().getPort());
            properties.getClient().setConnectionRequestTimeout(Duration.ofMillis(50));
            properties.getClient().setResponseTimeout(Duration.ofSeconds(2));
            properties.getClient().setRelaxedResponseTimeout(Duration.ofSeconds(2));
            PoolingHttpClientConnectionManager manager = new PoolingHttpClientConnectionManager();
            manager.setMaxTotal(1);
            manager.setDefaultMaxPerRoute(1);
            HttpClient httpClient = HttpClients.custom()
                    .setConnectionManager(manager)
                    .disableAutomaticRetries()
                    .build();
            PaymentMetrics metrics = new PaymentMetrics(
                    new SimpleMeterRegistry(), manager, new ResilienceComponents(properties));
            FraudClient client = new FraudClient(httpClient, new ObjectMapper(), properties, metrics);
            FraudCheckRequest request = new FraudCheckRequest(
                    "pay-1", "a-1", new BigDecimal("25.00"), "USD", "m-1", "req-1", "run-1");

            Future<FraudCheckResponse> first = clientExecutor.submit(
                    () -> client.check(request, false, new AtomicInteger()));
            waitForLease(manager);

            assertThatThrownBy(() -> client.check(request, false, new AtomicInteger()))
                    .isInstanceOf(FraudClientException.class)
                    .extracting(ex -> ((FraudClientException) ex).category())
                    .isEqualTo(ErrorCategory.CONNECTION_ACQUISITION_TIMEOUT);
            assertThat(first.get().fraudDecision()).isEqualTo(com.jhabindra.research.paymentservice.model.FraudDecision.APPROVE);
        } finally {
            clientExecutor.shutdownNow();
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    private void waitForLease(PoolingHttpClientConnectionManager manager) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            if (manager.getTotalStats().getLeased() == 1) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Timed out waiting for leased HTTP client connection");
    }

    private void slowApprove(HttpExchange exchange) throws IOException {
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        byte[] body = """
                {"requestId":"req-1","fraudDecision":"APPROVE","faultMode":"NORMAL",
                 "faultInjected":false,"processingLatencyMs":1,"configuredDelayMs":1}
                """.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }
}
