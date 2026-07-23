package com.jhabindra.research.paymentservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PaymentServiceIntegrationTest {

    private static final FraudStub FRAUD = new FraudStub();

    @LocalServerPort
    private int port;

    private final TestRestTemplate rest = new TestRestTemplate();

    @DynamicPropertySource
    static void paymentProperties(DynamicPropertyRegistry registry) {
        FRAUD.start();
        registry.add("payment.fraud.base-url", FRAUD::baseUrl);
        registry.add("payment.client.max-total-connections", () -> "1");
        registry.add("payment.client.max-connections-per-route", () -> "1");
        registry.add("payment.client.connection-request-timeout", () -> "100ms");
        registry.add("payment.client.connect-timeout", () -> "150ms");
        registry.add("payment.client.response-timeout", () -> "120ms");
        registry.add("payment.client.relaxed-response-timeout", () -> "2s");
        registry.add("payment.retry.max-attempts", () -> "3");
        registry.add("payment.retry.fixed-delay", () -> "10ms");
        registry.add("payment.retry.initial-delay", () -> "25ms");
        registry.add("payment.retry.multiplier", () -> "2.0");
        registry.add("payment.retry.jitter-factor", () -> "0.0");
        registry.add("payment.circuit-breaker.sliding-window-size", () -> "2");
        registry.add("payment.circuit-breaker.minimum-number-of-calls", () -> "2");
        registry.add("payment.circuit-breaker.failure-rate-threshold", () -> "50");
        registry.add("payment.circuit-breaker.wait-duration-in-open-state", () -> "250ms");
        registry.add("payment.circuit-breaker.permitted-number-of-calls-in-half-open-state", () -> "1");
        registry.add("payment.bulkhead.max-concurrent-calls", () -> "1");
        registry.add("payment.bulkhead.max-wait-duration", () -> "0ms");
        registry.add("payment.events.enabled", () -> "false");
        registry.add("spring.kafka.producer.retries", () -> "0");
        registry.add("spring.kafka.producer.properties.max.block.ms", () -> "50");
        registry.add("spring.kafka.producer.properties.request.timeout.ms", () -> "100");
        registry.add("spring.kafka.producer.properties.delivery.timeout.ms", () -> "500");
    }

    @AfterAll
    static void stopFraudStub() {
        FRAUD.stop();
    }

    @BeforeEach
    void resetRuntime() {
        FRAUD.reset(Scenario.NORMAL);
        postAdmin("/admin/resilience-mode?mode=BASELINE");
        postAdmin("/admin/ablation-cell?cell=NONE");
        postAdmin("/admin/idempotency-mode?mode=NONE");
    }

    @Test
    void validRequestIsApprovedOverRealHttpBoundary() {
        JsonNode response = payment("req-normal");

        assertThat(response.path("paymentStatus").asText()).isEqualTo("APPROVED");
        assertThat(response.path("fraudDecision").asText()).isEqualTo("APPROVE");
        assertThat(response.path("finalOutcome").asText()).isEqualTo("PAYMENT_APPROVED");
        assertThat(response.path("fraudServiceCallCount").asInt()).isEqualTo(1);
        assertThat(FRAUD.calls()).isEqualTo(1);
    }

    @Test
    void invalidRequestReturnsBadRequest() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"requestId":"","runId":"run-1","accountId":"a-1","merchantId":"m-1","amount":-1,"currency":"USD"}
                """;

        ResponseEntity<JsonNode> response = rest.postForEntity(
                url("/payments"), new HttpEntity<>(body, headers), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(FRAUD.calls()).isZero();
    }

    @Test
    void legitimateFraudRejectionIsNotAResilienceFailure() {
        FRAUD.reset(Scenario.REJECT);

        JsonNode response = payment("req-reject");

        assertThat(response.path("paymentStatus").asText()).isEqualTo("REJECTED");
        assertThat(response.path("fraudDecision").asText()).isEqualTo("REJECT");
        assertThat(response.path("finalOutcome").asText()).isEqualTo("FRAUD_REJECTED");
        assertThat(response.path("errorCategory").asText()).isEqualTo("NONE");
    }

    @Test
    void downstreamHttp500IsDistinguishedWithoutBaselineRetry() {
        FRAUD.reset(Scenario.HTTP_500);

        JsonNode response = payment("req-500");

        assertThat(response.path("paymentStatus").asText()).isEqualTo("FAILED");
        assertThat(response.path("errorCategory").asText()).isEqualTo("DOWNSTREAM_HTTP_5XX");
        assertThat(response.path("fraudServiceCallCount").asInt()).isEqualTo(1);
        assertThat(response.path("retryCount").asInt()).isZero();
    }

    @Test
    void fixedRetryCountsAttemptsAndRetries() {
        FRAUD.reset(Scenario.HTTP_500);
        postAdmin("/admin/ablation-cell?cell=FIXED_RETRY_ONLY");

        JsonNode response = payment("req-fixed-retry");

        assertThat(response.path("fraudServiceCallCount").asInt()).isEqualTo(3);
        assertThat(response.path("retryCount").asInt()).isEqualTo(2);
        assertThat(FRAUD.calls()).isEqualTo(3);
    }

    @Test
    void backoffRetryAddsMeasurableDelay() {
        FRAUD.reset(Scenario.HTTP_500);
        postAdmin("/admin/ablation-cell?cell=BACKOFF_ONLY");

        JsonNode response = payment("req-backoff");

        assertThat(response.path("fraudServiceCallCount").asInt()).isEqualTo(3);
        assertThat(response.path("retryCount").asInt()).isEqualTo(2);
        assertThat(response.path("totalLatencyMs").asLong()).isGreaterThanOrEqualTo(60L);
    }

    @Test
    void timeoutOnlyClassifiesSlowFraudResponseAsResponseTimeout() {
        FRAUD.reset(Scenario.SLOW);
        postAdmin("/admin/ablation-cell?cell=TIMEOUT_ONLY");

        JsonNode response = payment("req-timeout");

        assertThat(response.path("paymentStatus").asText()).isEqualTo("FAILED");
        assertThat(response.path("errorCategory").asText()).isEqualTo("RESPONSE_TIMEOUT");
    }

    @Test
    void malformedFraudResponseIsDistinguished() {
        FRAUD.reset(Scenario.MALFORMED);

        JsonNode response = payment("req-malformed");

        assertThat(response.path("errorCategory").asText()).isEqualTo("MALFORMED_DOWNSTREAM_RESPONSE");
    }

    @Test
    void circuitBreakerOpensAndRejectsWithoutFraudCall() {
        FRAUD.reset(Scenario.HTTP_500);
        postAdmin("/admin/ablation-cell?cell=CIRCUIT_BREAKER_ONLY");

        payment("req-cb-1");
        payment("req-cb-2");
        FRAUD.reset(Scenario.NORMAL);
        JsonNode rejected = payment("req-cb-3");

        assertThat(rejected.path("errorCategory").asText()).isEqualTo("CIRCUIT_OPEN");
        assertThat(rejected.path("fraudServiceCallCount").asInt()).isZero();
    }

    @Test
    void circuitBreakerAllowsHalfOpenRecovery() throws Exception {
        FRAUD.reset(Scenario.HTTP_500);
        postAdmin("/admin/ablation-cell?cell=CIRCUIT_BREAKER_ONLY");

        payment("req-recovery-1");
        payment("req-recovery-2");
        Thread.sleep(350);
        FRAUD.reset(Scenario.NORMAL);

        JsonNode recovered = payment("req-recovery-3");

        assertThat(recovered.path("paymentStatus").asText()).isEqualTo("APPROVED");
        assertThat(recovered.path("fraudServiceCallCount").asInt()).isEqualTo(1);
    }

    @Test
    void bulkheadRejectionIsDistinguishable() throws Exception {
        FRAUD.reset(Scenario.SLOW);
        postAdmin("/admin/ablation-cell?cell=BULKHEAD_ONLY");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<JsonNode> first = executor.submit(() -> payment("req-bulkhead-1"));
            waitForFraudCalls(1);
            JsonNode second = payment("req-bulkhead-2");

            assertThat(second.path("errorCategory").asText()).isEqualTo("BULKHEAD_REJECTED");
            assertThat(second.path("fraudServiceCallCount").asInt()).isZero();
            assertThat(first.get(3, TimeUnit.SECONDS).path("paymentStatus").asText()).isEqualTo("APPROVED");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void adminModeAndAblationSelectionAreValidatedAndReported() {
        JsonNode mode = postAdmin("/admin/resilience-mode?mode=CONTROLLED");
        JsonNode cell = postAdmin("/admin/ablation-cell?cell=FULL_RESILIENCE_STACK");

        assertThat(mode.path("currentMode").asText()).isEqualTo("CONTROLLED");
        assertThat(cell.path("currentAblationCell").asText()).isEqualTo("FULL_RESILIENCE_STACK");
        assertThat(cell.path("bulkheadEnabled").asBoolean()).isTrue();
        assertThat(cell.path("circuitBreakerEnabled").asBoolean()).isTrue();

        ResponseEntity<JsonNode> invalid = rest.postForEntity(
                url("/admin/resilience-mode?mode=bogus"), null, JsonNode.class);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void metricsIncrementAfterPaymentRequest() {
        double before = metricTotal("payment.requests.total");

        payment("req-metrics");

        double after = metricTotal("payment.requests.total");
        assertThat(after).isGreaterThan(before);
    }

    private JsonNode payment(String requestId) {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                url("/payments"), requestEntity(requestId), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private JsonNode postAdmin(String path) {
        ResponseEntity<JsonNode> response = rest.postForEntity(url(path), null, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private double metricTotal(String name) {
        ResponseEntity<JsonNode> response = rest.getForEntity(url("/actuator/metrics/" + name), JsonNode.class);
        if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
            return 0.0;
        }
        double total = 0.0;
        for (JsonNode measurement : response.getBody().path("measurements")) {
            total += measurement.path("value").asDouble();
        }
        return total;
    }

    private void waitForFraudCalls(int expectedCalls) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (FRAUD.calls() < expectedCalls && System.nanoTime() < deadlineNanos) {
            Thread.sleep(10);
        }
        assertThat(FRAUD.calls()).isGreaterThanOrEqualTo(expectedCalls);
    }

    private HttpEntity<Map<String, Object>> requestEntity(String requestId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> body = Map.of(
                "requestId", requestId,
                "runId", "run-1",
                "accountId", "account-1",
                "merchantId", "merchant-1",
                "amount", 25.00,
                "currency", "usd");
        return new HttpEntity<>(body, headers);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private enum Scenario {
        NORMAL,
        REJECT,
        HTTP_500,
        SLOW,
        MALFORMED
    }

    private static final class FraudStub {
        private final AtomicReference<Scenario> scenario = new AtomicReference<>(Scenario.NORMAL);
        private final AtomicInteger calls = new AtomicInteger();
        private HttpServer server;
        private ExecutorService executor;

        synchronized void start() {
            if (server != null) {
                return;
            }
            try {
                server = HttpServer.create(new InetSocketAddress(0), 0);
            } catch (IOException e) {
                throw new IllegalStateException("Could not start Fraud stub", e);
            }
            executor = Executors.newCachedThreadPool();
            server.createContext("/fraud/check", this::handle);
            server.setExecutor(executor);
            server.start();
        }

        void stop() {
            if (server != null) {
                server.stop(0);
            }
            if (executor != null) {
                executor.shutdownNow();
            }
        }

        String baseUrl() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        void reset(Scenario next) {
            scenario.set(next);
            calls.set(0);
        }

        int calls() {
            return calls.get();
        }

        private void handle(HttpExchange exchange) throws IOException {
            calls.incrementAndGet();
            Scenario current = scenario.get();
            if (current == Scenario.SLOW) {
                sleep(650);
            }

            switch (current) {
                case NORMAL -> respond(exchange, 200, fraudBody("APPROVE"));
                case REJECT -> respond(exchange, 200, fraudBody("REJECT"));
                case HTTP_500 -> respond(exchange, 500, "{\"message\":\"injected\"}");
                case MALFORMED -> respond(exchange, 200, "{\"requestId\":\"stub\"}");
                case SLOW -> respond(exchange, 200, fraudBody("APPROVE"));
            }
        }

        private String fraudBody(String decision) {
            return """
                    {"requestId":"stub-request","fraudDecision":"%s","faultMode":"NORMAL",
                     "faultInjected":false,"processingLatencyMs":1,"configuredDelayMs":1}
                    """.formatted(decision);
        }

        private void respond(HttpExchange exchange, int status, String body) throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }

        private void sleep(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
