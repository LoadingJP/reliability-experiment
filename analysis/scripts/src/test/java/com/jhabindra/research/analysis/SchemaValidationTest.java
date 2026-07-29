package com.jhabindra.research.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SchemaValidationTest {
    @TempDir
    Path tempDir;

    @Test
    void failsWhenRequiredJsonFieldIsMissing() throws Exception {
        Path dataset = tempDir.resolve("dataset");
        TestDatasets.writeMinimalDataset(dataset);
        Files.writeString(dataset.resolve("requests.json"), """
                [ {
                  "runId" : "test-run",
                  "scenarioId" : "baseline",
                  "iteration" : 1,
                  "requestIndex" : 0,
                  "requestId" : "req-1",
                  "startTime" : "2026-07-28T00:00:00Z",
                  "endTime" : "2026-07-28T00:00:00.100Z",
                  "httpStatus" : 200,
                  "success" : true,
                  "fraudMode" : "NORMAL",
                  "resilienceMode" : "BASELINE",
                  "idempotencyMode" : "ATOMIC",
                  "consumerMode" : "IDEMPOTENT",
                  "consumerFaultMode" : "NORMAL",
                  "concurrency" : 1
                } ]
                """, StandardCharsets.UTF_8);

        DataValidationException exception = assertThrows(DataValidationException.class,
                () -> new DatasetReader(AnalysisConfig.defaults()).read(dataset));

        assertTrue(exception.getMessage().contains("latencyMs"));
    }

    @Test
    void failsOnMalformedJson() throws Exception {
        Path dataset = tempDir.resolve("malformed");
        TestDatasets.writeMinimalDataset(dataset);
        Files.writeString(dataset.resolve("failures.json"), "[ {", StandardCharsets.UTF_8);

        DataValidationException exception = assertThrows(DataValidationException.class,
                () -> new DatasetReader(AnalysisConfig.defaults()).read(dataset));

        assertTrue(exception.getMessage().contains("Malformed JSON"));
    }
}
