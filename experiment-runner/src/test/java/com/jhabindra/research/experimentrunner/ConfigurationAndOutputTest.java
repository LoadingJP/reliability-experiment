package com.jhabindra.research.experimentrunner;

import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.config.CommandLineParser;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ExperimentConfigLoader;
import com.jhabindra.research.experimentrunner.config.RunnerOptions;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.config.ScenarioFamily;
import com.jhabindra.research.experimentrunner.core.ExperimentIds;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.ScenarioStatus;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;
import com.jhabindra.research.experimentrunner.output.ResultWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurationAndOutputTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesDefaultConfiguration() {
        ExperimentConfig config = ExperimentConfigLoader.load(null);

        assertFalse(config.getScenarios().isEmpty());
        assertEquals("http://localhost:8080", config.getServices().getPayment().getBaseUrl());
        assertTrue(config.getScenarios().stream().anyMatch(scenario -> scenario.getScenarioId().equals("baseline")));
    }

    @Test
    void appliesCommandLineOverrides() {
        RunnerOptions options = CommandLineParser.parse(new String[] {
                "--scenario", "baseline",
                "--run-id=run-test",
                "--output-dir", tempDir.toString()
        });
        ExperimentConfig config = ExperimentConfigLoader.load(null);

        config.applyOverrides(options);

        assertEquals("run-test", config.getRunner().getRunId());
        assertEquals(tempDir.toString(), config.getRunner().getOutputDirectory());
        assertEquals(1, config.getScenarios().size());
        assertEquals("baseline", config.getScenarios().getFirst().getScenarioId());
    }

    @Test
    void createsDeterministicRequestAndIdempotencyIds() {
        ScenarioDefinition scenario = new ScenarioDefinition();
        scenario.setScenarioId("IDEMPOTENCY Atomic");
        scenario.setFamily(ScenarioFamily.HTTP_IDEMPOTENCY);
        scenario.setIdempotencyKeyStrategy(com.jhabindra.research.experimentrunner.config.IdempotencyKeyStrategy.SAME_PER_SCENARIO);

        assertEquals("run-1-idempotency-atomic-i2-r7", ExperimentIds.requestId("Run 1", scenario, 2, 7));
        assertEquals("idem-run-1-idempotency-atomic-i2", ExperimentIds.idempotencyKey("Run 1", scenario, 2, 7));
        assertEquals(
                "run-20260102-030405",
                ExperimentIds.runId(Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC)));
    }

    @Test
    void writesJsonAndCsvOutputs() throws Exception {
        ResultWriter writer = new ResultWriter(tempDir, "run-output");
        RequestObservation observation = observation("error, with \"quote\"");
        ScenarioSummary summary = new ScenarioSummary(
                "run-output",
                "scenario",
                1,
                0,
                1,
                0D,
                12,
                12,
                12D,
                12D,
                12D,
                12D,
                0,
                0,
                0,
                null,
                null,
                null,
                null,
                null,
                ScenarioStatus.FAILED,
                null);

        writer.writeRequests(List.of(observation));
        writer.writeSummaries(List.of(summary));

        assertTrue(Files.exists(tempDir.resolve("run-output").resolve("requests.json")));
        String csv = Files.readString(tempDir.resolve("run-output").resolve("requests.csv"));
        assertTrue(csv.contains("\"error, with \"\"quote\"\"\""));
        assertTrue(Files.readString(tempDir.resolve("run-output").resolve("scenario-summary.csv")).contains("scenario"));
    }

    @Test
    void preventsOutputDirectoryCollision() {
        new ResultWriter(tempDir, "same-run");

        assertThrows(IllegalStateException.class, () -> new ResultWriter(tempDir, "same-run"));
    }

    private RequestObservation observation(String errorMessage) {
        return new RequestObservation(
                "run-output",
                "scenario",
                1,
                0,
                "request",
                "idem",
                "evt-pay-1",
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:01Z"),
                1000,
                500,
                false,
                null,
                false,
                "HTTP_500",
                errorMessage,
                "NORMAL",
                "BASELINE",
                "NONE",
                "IDEMPOTENT",
                "NORMAL",
                1,
                null,
                null,
                null,
                null,
                null,
                JsonSupport.mapper().createObjectNode());
    }
}
