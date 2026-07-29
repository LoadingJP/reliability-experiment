package com.jhabindra.research.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MissingColumnsTest {
    @TempDir
    Path tempDir;

    @Test
    void failsWhenRequiredCsvColumnIsMissing() throws Exception {
        Path dataset = tempDir.resolve("dataset");
        TestDatasets.writeMinimalDataset(dataset);
        Files.writeString(dataset.resolve("requests.csv"), """
                run_id,scenario_id,iteration,request_index,request_id,start_time,end_time,http_status,success,duplicate,fraud_mode,resilience_mode,idempotency_mode,consumer_mode,consumer_fault_mode,concurrency
                test-run,baseline,1,0,req-1,2026-07-28T00:00:00Z,2026-07-28T00:00:00.100Z,200,true,false,NORMAL,BASELINE,ATOMIC,IDEMPOTENT,NORMAL,1
                """, StandardCharsets.UTF_8);

        DataValidationException exception = assertThrows(DataValidationException.class,
                () -> new DatasetReader(AnalysisConfig.defaults()).read(dataset));

        assertTrue(exception.getMessage().contains("Missing required CSV columns"));
        assertTrue(exception.getMessage().contains("latency_ms"));
    }
}
