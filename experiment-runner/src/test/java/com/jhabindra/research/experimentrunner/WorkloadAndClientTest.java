package com.jhabindra.research.experimentrunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.client.PaymentClient;
import com.jhabindra.research.experimentrunner.config.PayloadSettings;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.core.WorkloadExecutor;
import com.jhabindra.research.experimentrunner.model.PaymentRequestBody;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkloadAndClientTest {

    @Test
    void executesSequentialWorkload() throws Exception {
        try (PaymentServer server = new PaymentServer(0)) {
            ScenarioDefinition scenario = scenario(3, 1);
            WorkloadExecutor executor = new WorkloadExecutor(new PaymentClient(server.baseUrl(), Duration.ofSeconds(2)), new PayloadSettings());

            List<RequestObservation> observations = executor.execute("run", scenario, 1, 3);

            assertEquals(3, observations.size());
            assertEquals(List.of(0, 1, 2), observations.stream().map(RequestObservation::requestIndex).toList());
            assertTrue(observations.stream().allMatch(RequestObservation::success));
        }
    }

    @Test
    void executesConcurrentWorkloadWithBoundedPool() throws Exception {
        try (PaymentServer server = new PaymentServer(75)) {
            ScenarioDefinition scenario = scenario(20, 5);
            WorkloadExecutor executor = new WorkloadExecutor(new PaymentClient(server.baseUrl(), Duration.ofSeconds(5)), new PayloadSettings());

            List<RequestObservation> observations = executor.execute("run", scenario, 1, 20);

            assertEquals(20, observations.size());
            assertTrue(server.maxActive.get() > 1);
            assertTrue(observations.stream().allMatch(RequestObservation::success));
        }
    }

    @Test
    void shutsDownExecutorCleanly() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(1);

        WorkloadExecutor.shutdown(executor);

        assertTrue(executor.isTerminated());
    }

    @Test
    void preservesInterruptedStatusDuringExecution() throws Exception {
        try (PaymentServer server = new PaymentServer(1000)) {
            ScenarioDefinition scenario = scenario(10, 5);
            WorkloadExecutor executor = new WorkloadExecutor(new PaymentClient(server.baseUrl(), Duration.ofSeconds(5)), new PayloadSettings());
            AtomicBoolean interruptedFlag = new AtomicBoolean(false);
            AtomicReference<Throwable> unexpected = new AtomicReference<>();
            Thread thread = new Thread(() -> {
                try {
                    executor.execute("run", scenario, 1, 10);
                } catch (InterruptedException ex) {
                    interruptedFlag.set(Thread.currentThread().isInterrupted());
                } catch (Throwable ex) {
                    unexpected.set(ex);
                }
            });

            thread.start();
            Thread.sleep(100);
            thread.interrupt();
            thread.join(3000);

            assertNull(unexpected.get());
            assertFalse(thread.isAlive());
            assertTrue(interruptedFlag.get());
        }
    }

    @Test
    void paymentClientCapturesTypedAndRawResponse() throws Exception {
        try (PaymentServer server = new PaymentServer(0)) {
            PaymentClient client = new PaymentClient(server.baseUrl(), Duration.ofSeconds(2));
            PaymentRequestBody request = new PaymentRequestBody(
                    "request-1",
                    "run",
                    "acct",
                    "merchant",
                    BigDecimal.ONE,
                    "USD",
                    "idem-1");

            PaymentClient.PaymentCallResult result = client.createPayment(request, "idem-1");

            assertEquals(200, result.response().statusCode());
            assertEquals("idem-1", server.lastIdempotencyKey.get());
            assertEquals("request-1", result.typedBody().requestId());
            assertEquals("request-1", result.rawBody().path("requestId").asText());
        }
    }

    @Test
    void detectsKafkaUnavailableOnUnusedPort() {
        assertFalse(com.jhabindra.research.experimentrunner.client.KafkaAvailability.canConnect(
                "localhost",
                1,
                Duration.ofMillis(50)));
    }

    private ScenarioDefinition scenario(int requestCount, int concurrency) {
        ScenarioDefinition scenario = new ScenarioDefinition();
        scenario.setScenarioId("workload");
        scenario.setRequestCount(requestCount);
        scenario.setConcurrency(concurrency);
        scenario.applyDefaults(new com.jhabindra.research.experimentrunner.config.RunnerSettings());
        return scenario;
    }

    private static class PaymentServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final long delayMs;
        private final AtomicInteger sequence = new AtomicInteger();
        private final AtomicInteger active = new AtomicInteger();
        private final AtomicInteger maxActive = new AtomicInteger();
        private final AtomicReference<String> lastIdempotencyKey = new AtomicReference<>();

        PaymentServer(long delayMs) throws IOException {
            this.delayMs = delayMs;
            server = HttpServer.create(new InetSocketAddress(0), 0);
            server.createContext("/payments", this::payments);
            server.setExecutor(executor);
            server.start();
        }

        String baseUrl() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        private void payments(HttpExchange exchange) throws IOException {
            active.incrementAndGet();
            maxActive.updateAndGet(previous -> Math.max(previous, active.get()));
            try {
                lastIdempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                if (delayMs > 0) {
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
                JsonNode request = JsonSupport.mapper().readTree(exchange.getRequestBody());
                int number = sequence.incrementAndGet();
                String response = """
                        {
                          "paymentId": "pay-%d",
                          "requestId": "%s",
                          "runId": "%s",
                          "paymentStatus": "APPROVED",
                          "fraudDecision": "APPROVE",
                          "resilienceMode": "BASELINE",
                          "ablationCell": "NONE",
                          "finalOutcome": "PAYMENT_APPROVED",
                          "totalLatencyMs": 5,
                          "fraudServiceCallCount": 1,
                          "retryCount": 0,
                          "errorCategory": "NONE",
                          "duplicate": false,
                          "idempotencyMode": "NONE",
                          "idempotencyStatus": null,
                          "originalPaymentId": null,
                          "conflictReason": null
                        }
                        """.formatted(number, request.path("requestId").asText(), request.path("runId").asText());
                byte[] body = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally {
                active.decrementAndGet();
                exchange.close();
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
