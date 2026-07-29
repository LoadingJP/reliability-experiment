package com.jhabindra.research.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

record StatSummary(
        int count,
        Long min,
        Double q1,
        Double median,
        Double mean,
        Double q3,
        Double p95,
        Double p99,
        Long max) {
}

final class Stats {
    private Stats() {
    }

    static StatSummary summarizeLongs(List<Long> values) {
        if (values.isEmpty()) {
            return new StatSummary(0, null, null, null, null, null, null, null, null);
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        double sum = 0.0;
        for (long value : sorted) {
            sum += value;
        }
        return new StatSummary(
                sorted.size(),
                sorted.get(0),
                quantile(sorted, 0.25),
                quantile(sorted, 0.50),
                sum / sorted.size(),
                quantile(sorted, 0.75),
                quantile(sorted, 0.95),
                quantile(sorted, 0.99),
                sorted.get(sorted.size() - 1));
    }

    static double quantile(List<Long> sortedValues, double percentile) {
        if (sortedValues.isEmpty()) {
            return Double.NaN;
        }
        if (sortedValues.size() == 1) {
            return sortedValues.get(0);
        }
        double index = (sortedValues.size() - 1) * percentile;
        int lower = (int) Math.floor(index);
        int upper = (int) Math.ceil(index);
        if (lower == upper) {
            return sortedValues.get(lower);
        }
        double fraction = index - lower;
        return sortedValues.get(lower) + (sortedValues.get(upper) - sortedValues.get(lower)) * fraction;
    }
}
