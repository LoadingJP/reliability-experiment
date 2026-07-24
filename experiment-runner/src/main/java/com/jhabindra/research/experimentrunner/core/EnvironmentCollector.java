package com.jhabindra.research.experimentrunner.core;

import com.jhabindra.research.experimentrunner.model.EnvironmentSnapshot;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public final class EnvironmentCollector {

    private EnvironmentCollector() {
    }

    public static EnvironmentSnapshot capture() {
        Map<String, String> safeProperties = new LinkedHashMap<>();
        safeProperties.put("java.home", System.getProperty("java.home"));
        safeProperties.put("java.vm.name", System.getProperty("java.vm.name"));
        safeProperties.put("file.encoding", System.getProperty("file.encoding"));
        safeProperties.put("user.timezone", System.getProperty("user.timezone"));
        return new EnvironmentSnapshot(
                Instant.now(),
                System.getProperty("java.version"),
                System.getProperty("java.vendor"),
                System.getProperty("os.name"),
                System.getProperty("os.version"),
                System.getProperty("os.arch"),
                System.getProperty("user.dir"),
                safeProperties);
    }
}
