package com.jhabindra.research.experimentrunner.model;

import java.time.Instant;
import java.util.Map;

public record EnvironmentSnapshot(
        Instant capturedAt,
        String javaVersion,
        String javaVendor,
        String osName,
        String osVersion,
        String osArch,
        String userDir,
        Map<String, String> environment) {
}
