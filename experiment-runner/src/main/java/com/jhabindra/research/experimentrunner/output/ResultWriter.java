package com.jhabindra.research.experimentrunner.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.model.EnvironmentSnapshot;
import com.jhabindra.research.experimentrunner.model.FailureRecord;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.RunMetadata;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ResultWriter {

    private final ObjectMapper mapper = JsonSupport.mapper();
    private final Path runDirectory;

    public ResultWriter(Path outputRoot, String runId) {
        this.runDirectory = outputRoot.resolve(runId).normalize();
        try {
            Files.createDirectories(outputRoot);
            if (Files.exists(runDirectory)) {
                throw new IllegalStateException("Run directory already exists: " + runDirectory);
            }
            Files.createDirectory(runDirectory);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create run directory: " + runDirectory, ex);
        }
    }

    public Path runDirectory() {
        return runDirectory;
    }

    public void writeMetadata(RunMetadata metadata) {
        writeJson("run-metadata.json", metadata);
    }

    public void writeEnvironment(EnvironmentSnapshot environment) {
        writeJson("environment.json", environment);
    }

    public void writeRequests(List<RequestObservation> observations) {
        writeJson("requests.json", observations);
        try {
            CsvFiles.writeRequests(runDirectory.resolve("requests.csv"), observations);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write requests.csv", ex);
        }
    }

    public void writeMetricsBefore(List<MetricSnapshot> snapshots) {
        writeJson("metrics-before.json", snapshots);
    }

    public void writeMetricsAfter(List<MetricSnapshot> snapshots) {
        writeJson("metrics-after.json", snapshots);
    }

    public void writeSummaries(List<ScenarioSummary> summaries) {
        writeJson("scenario-summary.json", summaries);
        try {
            CsvFiles.writeSummaries(runDirectory.resolve("scenario-summary.csv"), summaries);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write scenario-summary.csv", ex);
        }
    }

    public void writeFailures(List<FailureRecord> failures) {
        writeJson("failures.json", failures);
    }

    public void writeJson(String fileName, Object value) {
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(runDirectory.resolve(fileName).toFile(), value);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write " + fileName, ex);
        }
    }
}
