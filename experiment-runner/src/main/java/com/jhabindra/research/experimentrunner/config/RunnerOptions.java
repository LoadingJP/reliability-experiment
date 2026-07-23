package com.jhabindra.research.experimentrunner.config;

import java.nio.file.Path;

public record RunnerOptions(
        Path configPath,
        String selectedScenario,
        String runId,
        Path outputDirectory) {
}
