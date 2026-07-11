package com.jhabindra.research.fraudservice.config;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Mutable, runtime-adjustable fault-injection parameters. Initialized from
 * {@link FraudModeProperties} (the YAML-bound startup defaults) and updated
 * at runtime via {@code POST /admin/config} so experiment scripts can change
 * parameters between runs without a restart. Every field is validated on
 * write; invalid input is rejected with a deterministic {@link
 * IllegalArgumentException} rather than silently clamped or ignored.
 */
@Component
public class FraudRuntimeConfig {

    private final AtomicReference<Snapshot> snapshot;

    public FraudRuntimeConfig(FraudModeProperties defaults) {
        Snapshot initial = new Snapshot(
                defaults.getNormalLatencyMs(),
                defaults.getSlowLatencyMs(),
                defaults.getVariableLatencyMinMs(),
                defaults.getVariableLatencyMaxMs(),
                defaults.getIntermittentFailurePercent(),
                defaults.getTimeoutModeLatencyMs(),
                defaults.getHttpErrorStatusCode(),
                defaults.isBusinessRuleEnabled(),
                defaults.getBusinessRuleAmountThreshold(),
                defaults.getRandomSeed(),
                "default");
        validate(initial);
        this.snapshot = new AtomicReference<>(initial);
    }

    public Snapshot current() {
        return snapshot.get();
    }

    public synchronized void update(Snapshot proposed) {
        validate(proposed);
        snapshot.set(proposed);
    }

    public synchronized void setRunId(String runId) {
        Snapshot s = snapshot.get();
        snapshot.set(new Snapshot(
                s.normalLatencyMs(), s.slowLatencyMs(), s.variableLatencyMinMs(), s.variableLatencyMaxMs(),
                s.intermittentFailurePercent(), s.timeoutModeLatencyMs(), s.httpErrorStatusCode(),
                s.businessRuleEnabled(), s.businessRuleAmountThreshold(), s.randomSeed(), runId));
    }

    private static void validate(Snapshot s) {
        require(s.normalLatencyMs() >= 0, "normalLatencyMs must be >= 0");
        require(s.slowLatencyMs() >= 0, "slowLatencyMs must be >= 0");
        require(s.variableLatencyMinMs() >= 0, "variableLatencyMinMs must be >= 0");
        require(s.variableLatencyMaxMs() >= 0, "variableLatencyMaxMs must be >= 0");
        require(s.variableLatencyMinMs() <= s.variableLatencyMaxMs(),
                "variableLatencyMinMs (" + s.variableLatencyMinMs() + ") must be <= variableLatencyMaxMs ("
                        + s.variableLatencyMaxMs() + ")");
        require(s.intermittentFailurePercent() >= 0 && s.intermittentFailurePercent() <= 100,
                "intermittentFailurePercent must be between 0 and 100");
        require(s.timeoutModeLatencyMs() >= 0, "timeoutModeLatencyMs must be >= 0");
        require(s.httpErrorStatusCode() >= 400 && s.httpErrorStatusCode() <= 599,
                "httpErrorStatusCode must be a valid 4xx/5xx status code");
        require(s.businessRuleAmountThreshold() != null && s.businessRuleAmountThreshold().signum() >= 0,
                "businessRuleAmountThreshold must be >= 0");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public record Snapshot(
            long normalLatencyMs,
            long slowLatencyMs,
            long variableLatencyMinMs,
            long variableLatencyMaxMs,
            int intermittentFailurePercent,
            long timeoutModeLatencyMs,
            int httpErrorStatusCode,
            boolean businessRuleEnabled,
            java.math.BigDecimal businessRuleAmountThreshold,
            long randomSeed,
            String runId) {
    }
}
