package com.jhabindra.research.paymentservice.resilience;

import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.model.RetryStrategy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResiliencePlanTest {

    @Test
    void baselineHasNoResilienceMechanisms() {
        ResiliencePlan plan = ResiliencePlan.forSelection(ResilienceMode.BASELINE, AblationCell.NONE);

        assertThat(plan.timeoutEnabled()).isFalse();
        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.NONE);
        assertThat(plan.circuitBreakerEnabled()).isFalse();
        assertThat(plan.bulkheadEnabled()).isFalse();
    }

    @Test
    void naiveRetryUsesFixedRetryOnly() {
        ResiliencePlan plan = ResiliencePlan.forSelection(ResilienceMode.NAIVE_RETRY, AblationCell.NONE);

        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.FIXED);
        assertThat(plan.circuitBreakerEnabled()).isFalse();
        assertThat(plan.bulkheadEnabled()).isFalse();
    }

    @Test
    void controlledUsesFullStack() {
        ResiliencePlan plan = ResiliencePlan.forSelection(ResilienceMode.CONTROLLED, AblationCell.NONE);

        assertThat(plan.timeoutEnabled()).isTrue();
        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.BACKOFF_JITTER);
        assertThat(plan.circuitBreakerEnabled()).isTrue();
        assertThat(plan.bulkheadEnabled()).isTrue();
    }

    @Test
    void coordinatedIsControlledWithPlaceholderFlagOnly() {
        ResiliencePlan plan = ResiliencePlan.forSelection(ResilienceMode.COORDINATED, AblationCell.NONE);

        assertThat(plan.coordinatedPlaceholder()).isTrue();
        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.BACKOFF_JITTER);
        assertThat(plan.circuitBreakerEnabled()).isTrue();
        assertThat(plan.bulkheadEnabled()).isTrue();
    }

    @Test
    void ablationCellOverridesModeMechanisms() {
        ResiliencePlan plan = ResiliencePlan.forSelection(
                ResilienceMode.CONTROLLED, AblationCell.CIRCUIT_BREAKER_ONLY);

        assertThat(plan.timeoutEnabled()).isFalse();
        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.NONE);
        assertThat(plan.circuitBreakerEnabled()).isTrue();
        assertThat(plan.bulkheadEnabled()).isFalse();
    }

    @Test
    void fullResilienceStackAblationEnablesEveryMechanism() {
        ResiliencePlan plan = ResiliencePlan.forSelection(
                ResilienceMode.BASELINE, AblationCell.FULL_RESILIENCE_STACK);

        assertThat(plan.timeoutEnabled()).isTrue();
        assertThat(plan.retryStrategy()).isEqualTo(RetryStrategy.BACKOFF_JITTER);
        assertThat(plan.circuitBreakerEnabled()).isTrue();
        assertThat(plan.bulkheadEnabled()).isTrue();
    }
}
