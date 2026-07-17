package com.jhabindra.research.paymentservice.resilience;

import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.model.RetryStrategy;

public record ResiliencePlan(
        ResilienceMode mode,
        AblationCell ablationCell,
        boolean timeoutEnabled,
        RetryStrategy retryStrategy,
        boolean circuitBreakerEnabled,
        boolean bulkheadEnabled,
        boolean coordinatedPlaceholder) {

    public static ResiliencePlan forSelection(ResilienceMode mode, AblationCell ablationCell) {
        if (ablationCell != AblationCell.NONE) {
            return new ResiliencePlan(
                    mode,
                    ablationCell,
                    ablationCell.timeoutEnabled(),
                    ablationCell.retryStrategy(),
                    ablationCell.circuitBreakerEnabled(),
                    ablationCell.bulkheadEnabled(),
                    mode == ResilienceMode.COORDINATED);
        }

        return switch (mode) {
            case BASELINE -> new ResiliencePlan(mode, ablationCell, false, RetryStrategy.NONE, false, false, false);
            case NAIVE_RETRY -> new ResiliencePlan(mode, ablationCell, false, RetryStrategy.FIXED, false, false, false);
            case CONTROLLED -> new ResiliencePlan(mode, ablationCell, true, RetryStrategy.BACKOFF_JITTER, true, true, false);
            case COORDINATED -> new ResiliencePlan(mode, ablationCell, true, RetryStrategy.BACKOFF_JITTER, true, true, true);
        };
    }
}
