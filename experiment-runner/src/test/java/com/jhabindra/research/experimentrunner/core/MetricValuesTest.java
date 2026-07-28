package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MetricValuesTest {

    @Test
    void readsFiniteMetricValuesAndDeltas() {
        Map<String, JsonNode> before = metrics("metric.total", metric("COUNT", 4D));
        Map<String, JsonNode> after = metrics("metric.total", metric("COUNT", 9D));

        assertEquals(4D, MetricValues.value(before, "metric.total"));
        assertEquals(5L, MetricValues.deltaAsLong(before, after, "metric.total"));
    }

    @Test
    void treatsMissingOrErroredMetricsAsUnavailable() {
        Map<String, JsonNode> metrics = new LinkedHashMap<>();
        ObjectNode error = JsonSupport.mapper().createObjectNode();
        error.put("_error", "collection failed");
        metrics.put("errored.metric", error);
        metrics.put("empty.metric", metricWithoutMeasurements());

        assertNull(MetricValues.value(null, "missing.metric"));
        assertNull(MetricValues.value(metrics, "missing.metric"));
        assertNull(MetricValues.value(metrics, "errored.metric"));
        assertNull(MetricValues.value(metrics, "empty.metric"));
    }

    @Test
    void preservesValidZeroCounts() {
        Map<String, JsonNode> before = metrics("metric.total", metric("COUNT", 0D));
        Map<String, JsonNode> after = metrics("metric.total", metric("COUNT", 0D));

        assertEquals(0D, MetricValues.value(before, "metric.total"));
        assertEquals(0L, MetricValues.deltaAsLong(before, after, "metric.total"));
    }

    @Test
    void treatsTextualNonFiniteValuesAsUnavailable() {
        Map<String, JsonNode> before = metrics("metric.value", metric("VALUE", 1D));

        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", "NaN")), "metric.value"));
        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", "Infinity")), "metric.value"));
        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", "-Infinity")), "metric.value"));
        assertNull(MetricValues.deltaAsLong(before, metrics("metric.value", metric("VALUE", "NaN")), "metric.value"));
    }

    @Test
    void treatsNumericNonFiniteValuesAsUnavailable() {
        Map<String, JsonNode> before = metrics("metric.value", metric("VALUE", 1D));

        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", Double.NaN)), "metric.value"));
        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", Double.POSITIVE_INFINITY)), "metric.value"));
        assertNull(MetricValues.value(metrics("metric.value", metric("VALUE", Double.NEGATIVE_INFINITY)), "metric.value"));
        assertNull(MetricValues.deltaAsLong(before, metrics("metric.value", metric("VALUE", Double.NaN)), "metric.value"));
    }

    @Test
    void fallsBackToFirstFiniteMeasurementOnlyWhenPreferredStatisticsAreAbsent() {
        ObjectNode metric = JsonSupport.mapper().createObjectNode();
        ArrayNode measurements = metric.putArray("measurements");
        ObjectNode mean = measurements.addObject();
        mean.put("statistic", "MEAN");
        mean.put("value", 12D);

        assertEquals(12D, MetricValues.value(metrics("metric.mean", metric), "metric.mean"));
    }

    private static Map<String, JsonNode> metrics(String name, JsonNode metric) {
        Map<String, JsonNode> metrics = new LinkedHashMap<>();
        metrics.put(name, metric);
        return metrics;
    }

    private static ObjectNode metric(String statistic, double value) {
        ObjectNode node = metricWithoutMeasurements();
        ObjectNode measurement = (ObjectNode) node.withArray("measurements").addObject();
        measurement.put("statistic", statistic);
        measurement.put("value", value);
        return node;
    }

    private static ObjectNode metric(String statistic, String value) {
        ObjectNode node = metricWithoutMeasurements();
        ObjectNode measurement = (ObjectNode) node.withArray("measurements").addObject();
        measurement.put("statistic", statistic);
        measurement.put("value", value);
        return node;
    }

    private static ObjectNode metricWithoutMeasurements() {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        node.putArray("measurements");
        return node;
    }
}
