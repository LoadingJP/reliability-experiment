package com.jhabindra.research.fraudservice.config;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class FraudRuntimeConfigTest {

    private FraudRuntimeConfig newConfig() {
        return new FraudRuntimeConfig(new FraudModeProperties());
    }

    private FraudRuntimeConfig.Snapshot validSnapshot() {
        return new FraudRuntimeConfig.Snapshot(
                50L, 4000L, 100L, 2000L, 30, 3000L, 500,
                false, new BigDecimal("10000.00"), 42L, "default");
    }

    @Test
    void defaultsFromPropertiesAreValid() {
        FraudRuntimeConfig config = newConfig();
        assertThat(config.current().normalLatencyMs()).isEqualTo(50L);
        assertThat(config.current().businessRuleEnabled()).isFalse();
    }

    @Test
    void rejectsNegativeLatency() {
        FraudRuntimeConfig config = newConfig();
        FraudRuntimeConfig.Snapshot invalid = withNormalLatency(validSnapshot(), -1L);
        assertThatIllegalArgumentException().isThrownBy(() -> config.update(invalid));
    }

    @Test
    void rejectsFailurePercentAboveHundred() {
        FraudRuntimeConfig config = newConfig();
        FraudRuntimeConfig.Snapshot invalid = new FraudRuntimeConfig.Snapshot(
                50L, 4000L, 100L, 2000L, 101, 3000L, 500,
                false, new BigDecimal("10000.00"), 42L, "default");
        assertThatIllegalArgumentException().isThrownBy(() -> config.update(invalid));
    }

    @Test
    void rejectsFailurePercentBelowZero() {
        FraudRuntimeConfig config = newConfig();
        FraudRuntimeConfig.Snapshot invalid = new FraudRuntimeConfig.Snapshot(
                50L, 4000L, 100L, 2000L, -1, 3000L, 500,
                false, new BigDecimal("10000.00"), 42L, "default");
        assertThatIllegalArgumentException().isThrownBy(() -> config.update(invalid));
    }

    @Test
    void rejectsMinGreaterThanMaxVariableLatency() {
        FraudRuntimeConfig config = newConfig();
        FraudRuntimeConfig.Snapshot invalid = new FraudRuntimeConfig.Snapshot(
                50L, 4000L, 2000L, 100L, 30, 3000L, 500,
                false, new BigDecimal("10000.00"), 42L, "default");
        assertThatIllegalArgumentException().isThrownBy(() -> config.update(invalid));
    }

    @Test
    void rejectsInvalidHttpStatusCode() {
        FraudRuntimeConfig config = newConfig();
        FraudRuntimeConfig.Snapshot invalid = new FraudRuntimeConfig.Snapshot(
                50L, 4000L, 100L, 2000L, 30, 3000L, 999,
                false, new BigDecimal("10000.00"), 42L, "default");
        assertThatIllegalArgumentException().isThrownBy(() -> config.update(invalid));
    }

    @Test
    void acceptsValidUpdate() {
        FraudRuntimeConfig config = newConfig();
        config.update(validSnapshot());
        assertThat(config.current()).isEqualTo(validSnapshot());
    }

    private FraudRuntimeConfig.Snapshot withNormalLatency(FraudRuntimeConfig.Snapshot s, long normalLatencyMs) {
        return new FraudRuntimeConfig.Snapshot(
                normalLatencyMs, s.slowLatencyMs(), s.variableLatencyMinMs(), s.variableLatencyMaxMs(),
                s.intermittentFailurePercent(), s.timeoutModeLatencyMs(), s.httpErrorStatusCode(),
                s.businessRuleEnabled(), s.businessRuleAmountThreshold(), s.randomSeed(), s.runId());
    }
}
