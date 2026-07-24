package com.jhabindra.research.experimentrunner.model;

import com.jhabindra.research.experimentrunner.config.ExperimentConfig;

import java.time.Instant;
import java.util.Map;

public record RunMetadata(
        String runId,
        Instant startedAt,
        Instant completedAt,
        String startingCommit,
        String branch,
        ExperimentConfig configuration,
        Map<String, Object> serviceInfo) {
}
