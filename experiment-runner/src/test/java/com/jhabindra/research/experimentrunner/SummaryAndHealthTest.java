package com.jhabindra.research.experimentrunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jhabindra.research.experimentrunner.client.ActuatorClient;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.config.ScenarioFamily;
import com.jhabindra.research.experimentrunner.core.HealthGate;
import com.jhabindra.research.experimentrunner.core.LatencyStats;
import com.jhabindra.research.experimentrunner.core.MetricSnapshots;
import com.jhabindra.research.experimentrunner.core.ScenarioSummarizer;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.ScenarioStatus;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;
import com.jhabindra.research.experimentrunner.output.ResultWriter;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SummaryAndHealthTest {

    @TempDir
    Path tempDir;

    @Test
    void calculatesPercentilesWithLinearInterpolation() {
        LatencyStats stats = LatencyStats.from(List.of(10L, 20L, 30L, 40L));

        assertEquals(10, stats.minimum());
        assertEquals(40, stats.maximum());
        assertEquals(25D, stats.mean());
        assertEquals(25D, stats.median());
        assertEquals(38.5D, stats.p95(), 0.0001D);
        assertEquals(39.7D, stats.p99(), 0.0001D);
    }

    @Test
    void aggregatesIdempotencyAndRetryMeasurements() {
        ScenarioSummarizer summarizer = new ScenarioSummarizer();
        MetricSnapshot before = snapshot("before", 2, 10, 1, 1, 3);
        MetricSnapshot after = snapshot("after", 8, 13, 2, 2, 7);

        ScenarioSummary summary = summarizer.summarize(
                "run",
                "scenario",
                List.of(
                        observation(0, true, "pay-1", false, 200, 2, null),
                        observation(1, true, "pay-1", true, 200, 2, null),
                        observation(2, false, "pay-1", false, 409, 0, "PAYLOAD_MISMATCH")),
                before,
                after,
                ScenarioStatus.PASSED,
                null);

        assertEquals(3, summary.totalRequests());
        assertEquals(2, summary.successfulRequests());
        assertEquals(1, summary.distinctPaymentIds());
        assertEquals(1, summary.duplicateResponses());
        assertEquals(1, summary.conflicts());
        assertEquals(6L, summary.observedFraudCalls());
        assertEquals(2D, summary.retryAmplificationFactor());
        assertEquals(3L, summary.ledgerEntries());
        assertEquals(1L, summary.duplicateLedgerEffects());
        assertEquals(5L, summary.preventedDuplicates());
    }

    @Test
    void ignoresNonFiniteMetricValuesWhenSummarizing() throws Exception {
        ScenarioSummarizer summarizer = new ScenarioSummarizer();
        MetricSnapshot before = snapshot(
                "before",
                Map.of("fraud.requests.received", metric("COUNT", 0D)),
                Map.of("payment.idempotency.prevented.duplicate.executions.total", metric("COUNT", "NaN")),
                Map.of(
                        "event.consumer.ledger.effects.created.total", metric("COUNT", "NaN"),
                        "event.consumer.ledger.effects.duplicate.total", metric("COUNT", "NaN"),
                        "event.consumer.ledger.effects.prevented.total", metric("COUNT", "NaN")));
        MetricSnapshot after = snapshot(
                "after",
                Map.of("fraud.requests.received", metric("COUNT", "NaN")),
                Map.of("payment.idempotency.prevented.duplicate.executions.total", metric("COUNT", "NaN")),
                Map.of(
                        "event.consumer.ledger.effects.created.total", metric("COUNT", "NaN"),
                        "event.consumer.ledger.effects.duplicate.total", metric("COUNT", "NaN"),
                        "event.consumer.ledger.effects.prevented.total", metric("COUNT", "NaN")));

        ScenarioSummary summary = summarizer.summarize(
                "run",
                "scenario",
                List.of(
                        observation(0, true, "pay-1", false, 200, 2, null),
                        observation(1, true, "pay-2", false, 200, 3, null)),
                before,
                after,
                ScenarioStatus.PASSED,
                null);

        assertEquals(5L, summary.observedFraudCalls());
        assertEquals(2.5D, summary.retryAmplificationFactor());
        assertNull(summary.ledgerEntries());
        assertNull(summary.duplicateLedgerEffects());
        assertNull(summary.preventedDuplicates());

        ResultWriter writer = new ResultWriter(tempDir, "non-finite-summary");
        writer.writeSummaries(List.of(summary));
        String json = Files.readString(tempDir.resolve("non-finite-summary").resolve("scenario-summary.json"));
        assertTrue(json.contains("\"ledgerEntries\" : null"));
        assertFalse(json.contains("NaN"));
    }

    @Test
    void healthCheckTimesOutWhenServiceIsDown() throws Exception {
        try (SimpleServer server = new SimpleServer("{\"status\":\"DOWN\"}")) {
            HealthGate gate = new HealthGate(Duration.ofMillis(120), Duration.ofMillis(20));
            ActuatorClient client = new ActuatorClient(server.baseUrl(), Duration.ofMillis(100));

            assertThrows(IllegalStateException.class, () -> gate.waitForHealthy("test", client));
        }
    }

    @Test
    void reportsKafkaScenarioSkippedWhenDockerScenariosDisabled() throws Exception {
        ExperimentConfig config = new ExperimentConfig();
        config.getRunner().setRunId("skip-run");
        config.getRunner().setOutputDirectory(tempDir.toString());
        config.getRunner().setRequestTimeoutMillis(50);
        config.getRunner().setDelayBetweenScenariosMillis(0);
        ScenarioDefinition scenario = new ScenarioDefinition();
        scenario.setScenarioId("kafka-skip");
        scenario.setFamily(ScenarioFamily.KAFKA_REDELIVERY);
        scenario.setDockerOnly(true);
        scenario.setRequiresEventConsumer(true);
        config.setScenarios(List.of(scenario));
        config.applyDefaults();

        new com.jhabindra.research.experimentrunner.core.ExperimentRunner(config).run();

        String summary = Files.readString(tempDir.resolve("skip-run").resolve("scenario-summary.json"));
        assertTrue(summary.contains("\"scenarioStatus\" : \"SKIPPED\""));
        assertTrue(summary.contains("Docker-only scenario is disabled by configuration."));
    }

    private MetricSnapshot snapshot(String phase, double fraudCalls, double ledger, double duplicateLedger, double paymentPrevented, double eventPrevented) {
        Map<String, JsonNode> fraud = new LinkedHashMap<>();
        fraud.put("fraud.requests.received", metric(fraudCalls));
        Map<String, JsonNode> payment = new LinkedHashMap<>();
        payment.put("payment.idempotency.prevented.duplicate.executions.total", metric(paymentPrevented));
        Map<String, JsonNode> event = new LinkedHashMap<>();
        event.put("event.consumer.ledger.effects.created.total", metric(ledger));
        event.put("event.consumer.ledger.effects.duplicate.total", metric(duplicateLedger));
        event.put("event.consumer.ledger.effects.prevented.total", metric(eventPrevented));
        return snapshot(phase, fraud, payment, event);
    }

    private MetricSnapshot snapshot(
            String phase,
            Map<String, JsonNode> fraud,
            Map<String, JsonNode> payment,
            Map<String, JsonNode> event) {
        return new MetricSnapshot(
                "run",
                "scenario",
                phase,
                Instant.now(),
                fraud,
                payment,
                event,
                JsonSupport.mapper().createObjectNode(),
                JsonSupport.mapper().createObjectNode(),
                JsonSupport.mapper().createObjectNode());
    }

    private ObjectNode metric(double value) {
        return metric("COUNT", value);
    }

    private ObjectNode metric(String statistic, double value) {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        ArrayNode measurements = node.putArray("measurements");
        ObjectNode measurement = measurements.addObject();
        measurement.put("statistic", statistic);
        measurement.put("value", value);
        return node;
    }

    private ObjectNode metric(String statistic, String value) {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        ArrayNode measurements = node.putArray("measurements");
        ObjectNode measurement = measurements.addObject();
        measurement.put("statistic", statistic);
        measurement.put("value", value);
        return node;
    }

    private RequestObservation observation(
            int requestIndex,
            boolean success,
            String paymentId,
            boolean duplicate,
            int status,
            Integer fraudCalls,
            String conflictReason) {
        return new RequestObservation(
                "run",
                "scenario",
                1,
                requestIndex,
                "request-" + requestIndex,
                "idem",
                paymentId == null ? null : "evt-" + paymentId,
                Instant.now(),
                Instant.now(),
                10L + requestIndex,
                status,
                success,
                paymentId,
                duplicate,
                null,
                null,
                "NORMAL",
                "BASELINE",
                "ATOMIC",
                "IDEMPOTENT",
                "NORMAL",
                1,
                fraudCalls,
                fraudCalls == null ? null : Math.max(0, fraudCalls - 1),
                success ? "APPROVED" : "FAILED",
                success ? "PAYMENT_APPROVED" : "FAILED",
                conflictReason,
                JsonSupport.mapper().createObjectNode());
    }

    private static class SimpleServer implements AutoCloseable {
        private final HttpServer server;

        SimpleServer(String healthBody) throws Exception {
            server = HttpServer.create(new InetSocketAddress(0), 0);
            server.createContext("/actuator/health", exchange -> {
                byte[] body = healthBody.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
        }

        String baseUrl() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
