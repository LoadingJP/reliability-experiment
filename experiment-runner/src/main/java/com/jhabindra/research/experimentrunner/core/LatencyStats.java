package com.jhabindra.research.experimentrunner.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record LatencyStats(
        long minimum,
        long maximum,
        double mean,
        double median,
        double p95,
        double p99) {

    public static LatencyStats from(List<Long> latencies) {
        if (latencies == null || latencies.isEmpty()) {
            return new LatencyStats(0L, 0L, 0D, 0D, 0D, 0D);
        }
        List<Long> sorted = new ArrayList<>(latencies);
        Collections.sort(sorted);
        double total = 0D;
        for (long latency : sorted) {
            total += latency;
        }
        return new LatencyStats(
                sorted.getFirst(),
                sorted.getLast(),
                total / sorted.size(),
                percentile(sorted, 0.50D),
                percentile(sorted, 0.95D),
                percentile(sorted, 0.99D));
    }

    public static double percentile(List<Long> sortedValues, double percentile) {
        if (sortedValues == null || sortedValues.isEmpty()) {
            return 0D;
        }
        if (percentile <= 0D) {
            return sortedValues.getFirst();
        }
        if (percentile >= 1D) {
            return sortedValues.getLast();
        }
        double index = percentile * (sortedValues.size() - 1);
        int lower = (int) Math.floor(index);
        int upper = (int) Math.ceil(index);
        if (lower == upper) {
            return sortedValues.get(lower);
        }
        double weight = index - lower;
        return sortedValues.get(lower) + (sortedValues.get(upper) - sortedValues.get(lower)) * weight;
    }
}
