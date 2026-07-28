package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;
import java.util.OptionalDouble;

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
                OptionalDouble value = finiteValue(measurement.path("value"));
                return value.isPresent() ? value.getAsDouble() : null;
            }
        }
        OptionalDouble value = finiteValue(measurements.get(0).path("value"));
        return value.isPresent() ? value.getAsDouble() : null;
    }

    private static OptionalDouble finiteValue(JsonNode value) {
        if (!value.isNumber()) {
            return OptionalDouble.empty();
        }
        double number = value.asDouble();
        return Double.isFinite(number) ? OptionalDouble.of(number) : OptionalDouble.empty();
    }
}
