package com.jhabindra.research.fraudservice.service;

import com.jhabindra.research.fraudservice.config.FraudModeProperties;
import com.jhabindra.research.fraudservice.config.FraudRuntimeConfig;
import com.jhabindra.research.fraudservice.metrics.FraudMetrics;
import com.jhabindra.research.fraudservice.model.FraudCheckRequest;
import com.jhabindra.research.fraudservice.model.FraudCheckResponse;
import com.jhabindra.research.fraudservice.model.FraudCheckResponse.Decision;
import com.jhabindra.research.fraudservice.model.FraudMode;
import com.jhabindra.research.fraudservice.service.FraudEvaluationService.FraudHttpErrorException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure unit tests -- no Spring context, no network -- exercising the fault
 * modes and the business-decision/fault-injection separation directly.
 */
class FraudEvaluationServiceUnitTest {

    private static final FraudCheckRequest BASE_REQUEST =
            new FraudCheckRequest("p-1", "a-1", new BigDecimal("25.00"), "USD", "m-1", "req-1", "run-1");

    private FraudRuntimeConfig runtimeConfig;
    private FraudEvaluationService service;

    @BeforeEach
    void setUp() {
        FraudModeProperties properties = new FraudModeProperties();
        properties.setNormalLatencyMs(1);
        properties.setSlowLatencyMs(20);
        properties.setTimeoutModeLatencyMs(25);
        properties.setVariableLatencyMinMs(1);
        properties.setVariableLatencyMaxMs(10);
        properties.setIntermittentFailurePercent(100);
        this.runtimeConfig = new FraudRuntimeConfig(properties);
        this.service = new FraudEvaluationService(runtimeConfig, new FraudMetrics(new SimpleMeterRegistry()));
    }

    @Test
    void normalModeApprovesByDefaultWithNoFaultInjected() throws InterruptedException {
        service.setMode(FraudMode.NORMAL);
        FraudCheckResponse response = service.evaluate(BASE_REQUEST);

        assertThat(response.fraudDecision()).isEqualTo(Decision.APPROVE);
        assertThat(response.faultInjected()).isFalse();
        assertThat(response.faultMode()).isEqualTo(FraudMode.NORMAL);
        assertThat(response.requestId()).isEqualTo("req-1");
    }

    @Test
    void slowModeStillApprovesButFlagsFaultInjected() throws InterruptedException {
        service.setMode(FraudMode.SLOW);
        FraudCheckResponse response = service.evaluate(BASE_REQUEST);

        assertThat(response.fraudDecision()).isEqualTo(Decision.APPROVE);
        assertThat(response.faultInjected()).isTrue();
        assertThat(response.configuredDelayMs()).isEqualTo(20L);
    }

    @Test
    void businessRuleDisabledByDefaultMeansHighAmountStillApproved() throws InterruptedException {
        service.setMode(FraudMode.NORMAL);
        FraudCheckRequest highAmount =
                new FraudCheckRequest("p-2", "a-1", new BigDecimal("999999.00"), "USD", "m-1", "req-2", "run-1");

        FraudCheckResponse response = service.evaluate(highAmount);

        assertThat(response.fraudDecision()).isEqualTo(Decision.APPROVE);
    }

    @Test
    void businessRuleWhenExplicitlyEnabledRejectsAboveThreshold() throws InterruptedException {
        FraudRuntimeConfig.Snapshot current = runtimeConfig.current();
        runtimeConfig.update(new FraudRuntimeConfig.Snapshot(
                current.normalLatencyMs(), current.slowLatencyMs(), current.variableLatencyMinMs(),
                current.variableLatencyMaxMs(), current.intermittentFailurePercent(), current.timeoutModeLatencyMs(),
                current.httpErrorStatusCode(), true, new BigDecimal("100.00"), current.randomSeed(), current.runId()));
        service.setMode(FraudMode.NORMAL);

        FraudCheckRequest highAmount =
                new FraudCheckRequest("p-3", "a-1", new BigDecimal("500.00"), "USD", "m-1", "req-3", "run-1");
        FraudCheckResponse response = service.evaluate(highAmount);

        assertThat(response.fraudDecision()).isEqualTo(Decision.REJECT);
        assertThat(response.faultInjected()).isFalse();
    }

    @Test
    void httpErrorModeThrowsWithConfiguredStatusCode() {
        FraudRuntimeConfig.Snapshot current = runtimeConfig.current();
        runtimeConfig.update(new FraudRuntimeConfig.Snapshot(
                current.normalLatencyMs(), current.slowLatencyMs(), current.variableLatencyMinMs(),
                current.variableLatencyMaxMs(), current.intermittentFailurePercent(), current.timeoutModeLatencyMs(),
                503, current.businessRuleEnabled(), current.businessRuleAmountThreshold(),
                current.randomSeed(), current.runId()));
        service.setMode(FraudMode.HTTP_ERROR);

        assertThatThrownBy(() -> service.evaluate(BASE_REQUEST))
                .isInstanceOf(FraudHttpErrorException.class)
                .extracting(ex -> ((FraudHttpErrorException) ex).statusCode())
                .isEqualTo(503);
    }

    @Test
    void intermittentFailureAt100PercentAlwaysThrows() {
        service.setMode(FraudMode.INTERMITTENT_FAILURE);

        assertThatThrownBy(() -> service.evaluate(BASE_REQUEST))
                .isInstanceOf(FraudHttpErrorException.class);
    }

    @Test
    void variableLatencyDelayIsWithinConfiguredBounds() throws InterruptedException {
        service.setMode(FraudMode.VARIABLE_LATENCY);
        FraudCheckResponse response = service.evaluate(BASE_REQUEST);

        assertThat(response.configuredDelayMs()).isBetween(1L, 10L);
    }

    @Test
    void variableLatencySameRequestIdProducesSameDelayAcrossRepeatedCalls() throws InterruptedException {
        service.setMode(FraudMode.VARIABLE_LATENCY);
        FraudCheckResponse first = service.evaluate(BASE_REQUEST);

        // Re-run identical (seed, runId, requestId) via a fresh service instance,
        // simulating a separate process/run using the same experiment parameters.
        FraudEvaluationService secondInstance =
                new FraudEvaluationService(runtimeConfig, new FraudMetrics(new SimpleMeterRegistry()));
        secondInstance.setMode(FraudMode.VARIABLE_LATENCY);
        FraudCheckResponse second = secondInstance.evaluate(BASE_REQUEST);

        assertThat(second.configuredDelayMs()).isEqualTo(first.configuredDelayMs());
    }

    @Test
    void timeoutModeUsesOnlyItsOwnConfiguredLatencyRegardlessOfCallerTimeout() throws InterruptedException {
        // The Fraud Service has no concept of a "caller timeout" anywhere in its
        // configuration surface -- this test documents that TIMEOUT mode's delay
        // is fixed by timeoutModeLatencyMs alone.
        service.setMode(FraudMode.TIMEOUT);
        FraudCheckResponse response = service.evaluate(BASE_REQUEST);

        assertThat(response.configuredDelayMs()).isEqualTo(25L);
    }
}
