package com.jhabindra.research.fraudservice.service;

import com.jhabindra.research.fraudservice.config.FraudRuntimeConfig;
import com.jhabindra.research.fraudservice.config.FraudRuntimeConfig.Snapshot;
import com.jhabindra.research.fraudservice.metrics.FraudMetrics;
import com.jhabindra.research.fraudservice.model.FraudCheckRequest;
import com.jhabindra.research.fraudservice.model.FraudCheckResponse;
import com.jhabindra.research.fraudservice.model.FraudCheckResponse.Decision;
import com.jhabindra.research.fraudservice.model.FraudMode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Implements the fault modes plus the business fraud decision, kept strictly
 * separate per request: {@link FraudCheckResponse#fraudDecision()} answers
 * "is this payment fraudulent" while {@link FraudCheckResponse#faultInjected()}
 * answers "did the currently active fault mode alter this request's
 * handling". A reliability experiment reads only the latter; fraud-logic
 * behavior is governed only by the former.
 *
 * <p>All delay injection uses {@link Thread#sleep}, modeling a waiting /
 * I/O-bound gray failure: the handler thread is occupied and unavailable for
 * other work, but consumes negligible CPU. This does not model CPU
 * saturation, GC pressure, or lock contention -- see {@link FraudMode}
 * Javadoc for the full scope statement.
 *
 * <p>Stochastic modes ({@link FraudMode#VARIABLE_LATENCY}, {@link
 * FraudMode#INTERMITTENT_FAILURE}) derive their per-request decision from
 * {@link DeterministicSampler#forRequest}, seeded from (experiment seed, run
 * ID, request ID) only -- never from shared mutable RNG state -- so results
 * are reproducible regardless of concurrency or arrival order.
 */
@Service
public class FraudEvaluationService {

    private final FraudRuntimeConfig runtimeConfig;
    private final FraudMetrics metrics;
    private final AtomicReference<FraudMode> mode = new AtomicReference<>(FraudMode.NORMAL);

    public FraudEvaluationService(FraudRuntimeConfig runtimeConfig, FraudMetrics metrics) {
        this.runtimeConfig = runtimeConfig;
        this.metrics = metrics;
    }

    public FraudMode currentMode() {
        return mode.get();
    }

    public FraudMode setMode(FraudMode newMode) {
        return mode.getAndSet(newMode);
    }

    public FraudCheckResponse evaluate(FraudCheckRequest request) throws InterruptedException {
        FraudMode activeMode = mode.get();
        Snapshot config = runtimeConfig.current();
        String requestId = request.effectiveRequestId();
        String runId = (request.runId() == null || request.runId().isBlank()) ? config.runId() : request.runId();

        metrics.requestReceived(activeMode);
        long startNanos = System.nanoTime();

        try {
            DelayPlan plan = computeDelay(activeMode, config, runId, requestId);
            Thread.sleep(plan.delayMs());

            boolean injectError = isErrorInjected(activeMode, config, runId, requestId);
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;

            if (injectError) {
                int statusCode = (activeMode == FraudMode.HTTP_ERROR) ? config.httpErrorStatusCode() : 500;
                metrics.injectedError(activeMode);
                metrics.requestCompleted(activeMode, "injected_error", elapsedMs);
                throw new FraudHttpErrorException(statusCode,
                        "Injected fault mode=" + activeMode + " requestId=" + requestId);
            }

            Decision decision = decide(request, config);
            boolean faultInjected = activeMode != FraudMode.NORMAL;
            metrics.requestCompleted(activeMode, "success_" + decision.name().toLowerCase(), elapsedMs);
            if (decision == Decision.APPROVE) {
                metrics.approved();
            } else {
                metrics.rejected();
            }

            return new FraudCheckResponse(requestId, decision, activeMode, faultInjected, elapsedMs, plan.delayMs());
        } finally {
            metrics.requestFinished();
        }
    }

    private DelayPlan computeDelay(FraudMode activeMode, Snapshot config, String runId, String requestId) {
        return switch (activeMode) {
            case NORMAL -> new DelayPlan(config.normalLatencyMs());
            case SLOW -> new DelayPlan(config.slowLatencyMs());
            case TIMEOUT -> new DelayPlan(config.timeoutModeLatencyMs());
            case HTTP_ERROR -> new DelayPlan(config.normalLatencyMs());
            case INTERMITTENT_FAILURE -> new DelayPlan(config.normalLatencyMs());
            case VARIABLE_LATENCY -> {
                Random sample = DeterministicSampler.forRequest(config.randomSeed(), runId, requestId);
                long span = Math.max(1, config.variableLatencyMaxMs() - config.variableLatencyMinMs());
                long delay = config.variableLatencyMinMs() + Math.floorMod(sample.nextLong(), span);
                yield new DelayPlan(delay);
            }
        };
    }

    private boolean isErrorInjected(FraudMode activeMode, Snapshot config, String runId, String requestId) {
        if (activeMode == FraudMode.HTTP_ERROR) {
            return true;
        }
        if (activeMode == FraudMode.INTERMITTENT_FAILURE) {
            Random sample = DeterministicSampler.forRequest(config.randomSeed(), runId, requestId);
            int roll = Math.floorMod(sample.nextInt(), 100);
            return roll < config.intermittentFailurePercent();
        }
        return false;
    }

    /**
     * The business fraud decision. Independent of fault mode. Always APPROVE
     * unless {@code businessRuleEnabled=true}, in which case amounts above the
     * configured threshold are rejected as a genuine (non-fault) decision.
     */
    private Decision decide(FraudCheckRequest request, Snapshot config) {
        if (!config.businessRuleEnabled()) {
            return Decision.APPROVE;
        }
        BigDecimal amount = request.amount();
        if (amount != null && amount.compareTo(config.businessRuleAmountThreshold()) > 0) {
            return Decision.REJECT;
        }
        return Decision.APPROVE;
    }

    private record DelayPlan(long delayMs) {
    }

    /** Thrown for HTTP_ERROR mode and the failing fraction of INTERMITTENT_FAILURE. */
    public static class FraudHttpErrorException extends RuntimeException {
        private final int statusCode;

        public FraudHttpErrorException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public int statusCode() {
            return statusCode;
        }
    }
}
