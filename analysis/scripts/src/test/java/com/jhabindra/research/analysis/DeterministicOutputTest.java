package com.jhabindra.research.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class DeterministicOutputTest {
    @TempDir
    Path tempDir;

    @Test
    void rerunningPipelineProducesIdenticalOutputs() throws Exception {
        Path dataset = tempDir.resolve("dataset");
        Path output = tempDir.resolve("analysis-output");
        TestDatasets.writeMinimalDataset(dataset);

        AnalysisPipeline pipeline = new AnalysisPipeline(AnalysisConfig.defaults());
        pipeline.run(dataset, output);
        Map<String, byte[]> firstSnapshot = snapshot(output);

        pipeline.run(dataset, output);
        Map<String, byte[]> secondSnapshot = snapshot(output);

        assertEquals(firstSnapshot.keySet(), secondSnapshot.keySet());
        for (String file : firstSnapshot.keySet()) {
            assertEquals(new String(firstSnapshot.get(file)), new String(secondSnapshot.get(file)), file);
        }
    }

    private Map<String, byte[]> snapshot(Path root) throws Exception {
        Map<String, byte[]> files = new TreeMap<>();
        try (var stream = Files.walk(root)) {
            for (Path path : stream.filter(Files::isRegularFile).toList()) {
                files.put(root.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
            }
        }
        return files;
    }
}
