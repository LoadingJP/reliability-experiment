package com.jhabindra.research.fraudservice.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * YAML-bound startup defaults for fault injection. These are the values the
 * process boots with; {@link FraudRuntimeConfig} holds the live, mutable
 * values that experiment scripts adjust at runtime via {@code /admin/config}.
 */
@ConfigurationProperties(prefix = "fraud.fault")
public class FraudModeProperties {

    private long normalLatencyMs = 50;
    private long slowLatencyMs = 4000;
    private long variableLatencyMinMs = 100;
    private long variableLatencyMaxMs = 2000;
    private int intermittentFailurePercent = 30;
    private long timeoutModeLatencyMs = 3000;
    private long randomSeed = 42L;

    /** Status code returned by HTTP_ERROR mode. Must be a valid 4xx/5xx code. */
    private int httpErrorStatusCode = 500;

    /**
     * Whether the inherited amount-threshold business rejection rule is active.
     * Disabled by default in all standard experimental profiles: reliability
     * success/failure must not be confounded with a legitimate fraud rejection.
     * If enabled, requests above {@link #businessRuleAmountThreshold} are
     * rejected as a genuine fraud decision, independent of fault injection.
     */
    private boolean businessRuleEnabled = false;

    private BigDecimal businessRuleAmountThreshold = new BigDecimal("10000.00");

    public long getNormalLatencyMs() {
        return normalLatencyMs;
    }

    public void setNormalLatencyMs(long normalLatencyMs) {
        this.normalLatencyMs = normalLatencyMs;
    }

    public long getSlowLatencyMs() {
        return slowLatencyMs;
    }

    public void setSlowLatencyMs(long slowLatencyMs) {
        this.slowLatencyMs = slowLatencyMs;
    }

    public long getVariableLatencyMinMs() {
        return variableLatencyMinMs;
    }

    public void setVariableLatencyMinMs(long variableLatencyMinMs) {
        this.variableLatencyMinMs = variableLatencyMinMs;
    }

    public long getVariableLatencyMaxMs() {
        return variableLatencyMaxMs;
    }

    public void setVariableLatencyMaxMs(long variableLatencyMaxMs) {
        this.variableLatencyMaxMs = variableLatencyMaxMs;
    }

    public int getIntermittentFailurePercent() {
        return intermittentFailurePercent;
    }

    public void setIntermittentFailurePercent(int intermittentFailurePercent) {
        this.intermittentFailurePercent = intermittentFailurePercent;
    }

    public long getTimeoutModeLatencyMs() {
        return timeoutModeLatencyMs;
    }

    public void setTimeoutModeLatencyMs(long timeoutModeLatencyMs) {
        this.timeoutModeLatencyMs = timeoutModeLatencyMs;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long randomSeed) {
        this.randomSeed = randomSeed;
    }

    public int getHttpErrorStatusCode() {
        return httpErrorStatusCode;
    }

    public void setHttpErrorStatusCode(int httpErrorStatusCode) {
        this.httpErrorStatusCode = httpErrorStatusCode;
    }

    public boolean isBusinessRuleEnabled() {
        return businessRuleEnabled;
    }

    public void setBusinessRuleEnabled(boolean businessRuleEnabled) {
        this.businessRuleEnabled = businessRuleEnabled;
    }

    public BigDecimal getBusinessRuleAmountThreshold() {
        return businessRuleAmountThreshold;
    }

    public void setBusinessRuleAmountThreshold(BigDecimal businessRuleAmountThreshold) {
        this.businessRuleAmountThreshold = businessRuleAmountThreshold;
    }
}
