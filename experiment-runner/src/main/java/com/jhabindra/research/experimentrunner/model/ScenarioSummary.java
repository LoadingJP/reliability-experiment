package com.jhabindra.research.experimentrunner.model;

public record ScenarioSummary(
        String runId,
        String scenarioId,
        int totalRequests,
        int successfulRequests,
        int failedRequests,
        double successRate,
        long minimumLatencyMs,
        long maximumLatencyMs,
        double meanLatencyMs,
        double medianLatencyMs,
        double p95LatencyMs,
        double p99LatencyMs,
        int distinctPaymentIds,
        int duplicateResponses,
        int conflicts,
        Long observedFraudCalls,
        Double retryAmplificationFactor,
        Long ledgerEntries,
        Long duplicateLedgerEffects,
        Long preventedDuplicates,
        ScenarioStatus scenarioStatus,
        String skipReason) {
}
