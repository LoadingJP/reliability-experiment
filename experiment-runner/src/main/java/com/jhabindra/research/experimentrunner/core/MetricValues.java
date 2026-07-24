package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

public final class MetricValues {

    private MetricValues() {
    }

    public static Long deltaAsLong(Map<String, JsonNode> before, Map<String, JsonNode> after, String metricName) {
        Double beforeValue = value(before, metricName);
        Double afterValue = value(after, metricName);
        if (beforeValue == null || afterValue == null) {
            return null;
        }
        return Math.round(afterValue - beforeValue);
    }

    public static Double value(Map<String, JsonNode> metrics, String metricName) {
        if (metrics == null) {
            return null;
        }
        JsonNode metric = metrics.get(metricName);
        if (metric == null || metric.has("_error")) {
            return null;
        }
        JsonNode measurements = metric.path("measurements");
        if (!measurements.isArray() || measurements.isEmpty()) {
            return null;
        }
        for (JsonNode measurement : measurements) {
            String statistic = measurement.path("statistic").asText();
            if ("COUNT".equalsIgnoreCase(statistic) || "VALUE".equalsIgnoreCase(statistic) || "TOTAL".equalsIgnoreCase(statistic)) {
                return measurement.path("value").asDouble();
            }
        }
        return measurements.get(0).path("value").asDouble();
    }
}
