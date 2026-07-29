package com.jhabindra.research.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class JsonParsingTest {
    @TempDir
    Path tempDir;

    @Test
    void readsRequestJsonExtras() throws Exception {
        Path dataset = tempDir.resolve("dataset");
        TestDatasets.writeMinimalDataset(dataset);

        ExperimentDataset parsed = new DatasetReader(AnalysisConfig.defaults()).read(dataset);

        assertEquals("test-run", parsed.metadata().runId());
        assertEquals(2, parsed.requests().size());
        assertEquals(0, parsed.requests().get(0).retryCount());
        assertTrue(parsed.warnings().isEmpty());
    }
}
