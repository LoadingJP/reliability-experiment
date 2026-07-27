package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jhabindra.research.experimentrunner.client.ActuatorClient;
import com.jhabindra.research.experimentrunner.client.EventConsumerAdminClient;
import com.jhabindra.research.experimentrunner.client.FraudAdminClient;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.client.KafkaAvailability;
import com.jhabindra.research.experimentrunner.client.PaymentAdminClient;
import com.jhabindra.research.experimentrunner.client.PaymentClient;
import com.jhabindra.research.experimentrunner.client.ServiceClientException;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.config.ScenarioFamily;
import com.jhabindra.research.experimentrunner.model.FailureRecord;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.RunMetadata;
import com.jhabindra.research.experimentrunner.model.ScenarioStatus;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;
import com.jhabindra.research.experimentrunner.output.ResultWriter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ExperimentRunner {

    private final ExperimentConfig config;
    private final ActuatorClient fraudActuator;
    private final ActuatorClient paymentActuator;
    private final ActuatorClient eventConsumerActuator;
    private final FraudAdminClient fraudAdmin;
    private final PaymentAdminClient paymentAdmin;
    private final EventConsumerAdminClient eventConsumerAdmin;
    private final WorkloadExecutor workloadExecutor;
    private final MetricSnapshots metricSnapshots;
    private final ScenarioSummarizer summarizer = new ScenarioSummarizer();
    private final HealthGate healthGate;

    public ExperimentRunner(ExperimentConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        Duration timeout = Duration.ofMillis(config.getRunner().getRequestTimeoutMillis());
        this.fraudActuator = new ActuatorClient(config.getServices().getFraud().getBaseUrl(), timeout);
        this.paymentActuator = new ActuatorClient(config.getServices().getPayment().getBaseUrl(), timeout);
        this.eventConsumerActuator = new ActuatorClient(config.getServices().getEventConsumer().getBaseUrl(), timeout);
        this.fraudAdmin = new FraudAdminClient(config.getServices().getFraud().getBaseUrl(), timeout);
        this.paymentAdmin = new PaymentAdminClient(config.getServices().getPayment().getBaseUrl(), timeout);
        this.eventConsumerAdmin = new EventConsumerAdminClient(config.getServices().getEventConsumer().getBaseUrl(), timeout);
        this.workloadExecutor = new WorkloadExecutor(new PaymentClient(config.getServices().getPayment().getBaseUrl(), timeout), config.getPayload());
        this.metricSnapshots = new MetricSnapshots(
                fraudActuator,
                paymentActuator,
                eventConsumerActuator,
                fraudAdmin,
                paymentAdmin,
                eventConsumerAdmin);
        this.healthGate = new HealthGate(
                Duration.ofMillis(config.getRunner().getHealthTimeoutMillis()),
                Duration.ofMillis(config.getRunner().getHealthPollMillis()));
    }

    public void run() throws InterruptedException {
        String runId = config.getRunner().getRunId();
        if (runId == null || runId.isBlank()) {
            runId = ExperimentIds.runId(Clock.systemUTC());
            config.getRunner().setRunId(runId);
        }
        ResultWriter writer = new ResultWriter(config.outputRoot(), runId);
        Instant startedAt = Instant.now();
        writer.writeEnvironment(EnvironmentCollector.capture());

        List<RequestObservation> observations = new ArrayList<>();
        List<MetricSnapshot> metricsBefore = new ArrayList<>();
        List<MetricSnapshot> metricsAfter = new ArrayList<>();
        List<ScenarioSummary> summaries = new ArrayList<>();
        List<FailureRecord> failures = new ArrayList<>();

        writer.writeMetadata(metadata(runId, startedAt, null));
        flush(writer, observations, metricsBefore, metricsAfter, summaries, failures);

        for (ScenarioDefinition scenario : config.getScenarios()) {
            executeScenario(runId, scenario, observations, metricsBefore, metricsAfter, summaries, failures);
            flush(writer, observations, metricsBefore, metricsAfter, summaries, failures);
            delayBetweenScenarios();
        }

        writer.writeMetadata(metadata(runId, startedAt, Instant.now()));
        flush(writer, observations, metricsBefore, metricsAfter, summaries, failures);
    }

    private void executeScenario(
            String runId,
            ScenarioDefinition scenario,
            List<RequestObservation> allObservations,
            List<MetricSnapshot> metricsBefore,
            List<MetricSnapshot> metricsAfter,
            List<ScenarioSummary> summaries,
            List<FailureRecord> failures) throws InterruptedException {
        List<RequestObservation> scenarioObservations = new ArrayList<>();
        MetricSnapshot before = MetricSnapshots.empty(runId, scenario.getScenarioId(), "before");
        MetricSnapshot after = MetricSnapshots.empty(runId, scenario.getScenarioId(), "after");
        try {
            String skipReason = skipReason(scenario);
            if (skipReason != null) {
                summaries.add(summarizer.skipped(runId, scenario.getScenarioId(), skipReason));
                failures.add(new FailureRecord(
                        runId,
                        scenario.getScenarioId(),
                        null,
                        null,
                        "precondition",
                        "SKIPPED",
                        skipReason,
                        Instant.now()));
                return;
            }

            waitForServices(scenario);
            configureServices(scenario);
            workloadExecutor.runWarmup(runId, scenario);

            String scenarioKey = ExperimentIds.idempotencyKey(runId, scenario, 1, 0);
            before = metricSnapshots.capture(runId, scenario.getScenarioId(), "before", scenarioKey, null);
            metricsBefore.add(before);
            for (int iteration = 1; iteration <= scenario.getIterations(); iteration++) {
                scenarioObservations.addAll(workloadExecutor.execute(runId, scenario, iteration, scenario.getRequestCount()));
            }
            String eventId = firstSuccessfulEventId(scenarioObservations);
            if (scenario.isRequiresEventConsumer() && eventId != null) {
                waitForLedgerObservation(eventId);
            }
            if (scenario.getFamily() == ScenarioFamily.KAFKA_REDELIVERY) {
                waitForKafkaRedelivery(before);
            }
            after = metricSnapshots.capture(runId, scenario.getScenarioId(), "after", scenarioKey, eventId);
            metricsAfter.add(after);
            allObservations.addAll(scenarioObservations);
            summaries.add(summarizer.summarize(
                    runId,
                    scenario.getScenarioId(),
                    scenarioObservations,
                    before,
                    after,
                    ScenarioStatus.PASSED,
                    null));
        } catch (InterruptedException ex) {
            allObservations.addAll(scenarioObservations);
            failures.add(failure(runId, scenario, "interrupted", ex));
            summaries.add(summarizer.summarize(
                    runId,
                    scenario.getScenarioId(),
                    scenarioObservations,
                    before,
                    after,
                    ScenarioStatus.FAILED,
                    null));
            Thread.currentThread().interrupt();
            throw ex;
        } catch (RuntimeException ex) {
            allObservations.addAll(scenarioObservations);
            failures.add(failure(runId, scenario, "scenario", ex));
            if (before != null && !metricsBefore.contains(before)) {
                metricsBefore.add(before);
            }
            after = metricSnapshots.capture(runId, scenario.getScenarioId(), "after-failure", null, null);
            metricsAfter.add(after);
            summaries.add(summarizer.summarize(
                    runId,
                    scenario.getScenarioId(),
                    scenarioObservations,
                    before,
                    after,
                    ScenarioStatus.FAILED,
                    null));
        }
    }

    private void waitForServices(ScenarioDefinition scenario) throws InterruptedException {
        healthGate.waitForHealthy("Fraud Service", fraudActuator);
        healthGate.waitForHealthy("Payment Service", paymentActuator);
        if (scenario.isRequiresEventConsumer()) {
            healthGate.waitForHealthy("Event Consumer", eventConsumerActuator);
        }
    }

    static String firstSuccessfulEventId(List<RequestObservation> observations) {
        return observations.stream()
                .filter(RequestObservation::success)
                .map(RequestObservation::eventId)
                .filter(Objects::nonNull)
                .filter(eventId -> !eventId.isBlank())
                .findFirst()
                .orElse(null);
    }

    private void configureServices(ScenarioDefinition scenario) {
        fraudAdmin.setMode(scenario.getFraudMode());
        paymentAdmin.setResilienceMode(scenario.getResilienceMode());
        paymentAdmin.setIdempotencyMode(scenario.getIdempotencyMode());
        if (scenario.isRequiresEventConsumer()) {
            eventConsumerAdmin.setMode(scenario.getConsumerMode());
            eventConsumerAdmin.setFaultMode(scenario.getConsumerFaultMode());
        }
    }

    private String skipReason(ScenarioDefinition scenario) {
        if (scenario.isRequiresExternalRestart()) {
            return "Scenario requires external process restart orchestration; no restart command is configured.";
        }
        if (scenario.isDockerOnly() && !config.getRunner().isDockerScenariosEnabled()) {
            return "Docker-only scenario is disabled by configuration.";
        }
        if (scenario.isDockerOnly() && !KafkaAvailability.canConnect("localhost", 9092, Duration.ofSeconds(2))) {
            return "Kafka broker on localhost:9092 is unavailable.";
        }
        return null;
    }

    private void waitForKafkaRedelivery(MetricSnapshot before) throws InterruptedException {
        Instant deadline = Instant.now().plusMillis(config.getRunner().getHealthTimeoutMillis());
        while (Instant.now().isBefore(deadline)) {
            Map<String, JsonNode> current = eventConsumerActuator.metrics();
            Long redeliveries = MetricValues.deltaAsLong(
                    before.eventConsumerMetrics(),
                    current,
                    "event.consumer.events.redeliveries.total");
            if (redeliveries != null && redeliveries > 0) {
                return;
            }
            Thread.sleep(config.getRunner().getHealthPollMillis());
        }
        throw new IllegalStateException("Kafka redelivery was not observed before timeout");
    }

    private void waitForLedgerObservation(String eventId) throws InterruptedException {
        Instant deadline = Instant.now().plusMillis(config.getRunner().getHealthTimeoutMillis());
        while (Instant.now().isBefore(deadline)) {
            JsonNode status = eventConsumerAdmin.status(eventId);
            if (status.path("ledgerRowsForEventId").asLong(0L) > 0L) {
                return;
            }
            Thread.sleep(config.getRunner().getHealthPollMillis());
        }
        throw new IllegalStateException("Ledger entry for " + eventId + " was not observed before timeout");
    }

    private void delayBetweenScenarios() throws InterruptedException {
        long delay = config.getRunner().getDelayBetweenScenariosMillis();
        if (delay > 0) {
            Thread.sleep(delay);
        }
    }

    private FailureRecord failure(String runId, ScenarioDefinition scenario, String phase, Exception ex) {
        String errorType = ex instanceof ServiceClientException serviceClientException
                ? serviceClientException.errorType()
                : ex.getClass().getSimpleName();
        return new FailureRecord(
                runId,
                scenario.getScenarioId(),
                null,
                null,
                phase,
                errorType,
                ex.getMessage(),
                Instant.now());
    }

    private void flush(
            ResultWriter writer,
            List<RequestObservation> observations,
            List<MetricSnapshot> metricsBefore,
            List<MetricSnapshot> metricsAfter,
            List<ScenarioSummary> summaries,
            List<FailureRecord> failures) {
        writer.writeRequests(observations);
        writer.writeMetricsBefore(metricsBefore);
        writer.writeMetricsAfter(metricsAfter);
        writer.writeSummaries(summaries);
        writer.writeFailures(failures);
    }

    private RunMetadata metadata(String runId, Instant startedAt, Instant completedAt) {
        return new RunMetadata(
                runId,
                startedAt,
                completedAt,
                GitMetadata.commit(),
                GitMetadata.branch(),
                config,
                serviceInfo());
    }

    private Map<String, Object> serviceInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("fraudService", safeInfo(fraudActuator));
        info.put("paymentService", safeInfo(paymentActuator));
        info.put("eventConsumer", safeInfo(eventConsumerActuator));
        return info;
    }

    private Object safeInfo(ActuatorClient client) {
        try {
            return client.info();
        } catch (RuntimeException ex) {
            ObjectNode node = JsonSupport.mapper().createObjectNode();
            node.put("_error", ex.getMessage());
            return node;
        }
    }
}
