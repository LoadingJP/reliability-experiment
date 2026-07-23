package com.jhabindra.research.paymentservice.idempotency;

import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class IdempotencyRuntimeConfig {

    private final AtomicReference<IdempotencyMode> mode;
    private final Duration staleAfter;
    private final Duration inProgressWaitTimeout;
    private final Duration inProgressPollInterval;

    public IdempotencyRuntimeConfig(PaymentServiceProperties properties) {
        this.mode = new AtomicReference<>(properties.getIdempotency().getMode());
        this.staleAfter = properties.getIdempotency().getStaleAfter();
        this.inProgressWaitTimeout = properties.getIdempotency().getInProgressWaitTimeout();
        this.inProgressPollInterval = properties.getIdempotency().getInProgressPollInterval();
    }

    public IdempotencyMode currentMode() {
        return mode.get();
    }

    public IdempotencyMode setMode(IdempotencyMode newMode) {
        return mode.getAndSet(newMode);
    }

    public Duration staleAfter() {
        return staleAfter;
    }

    public Duration inProgressWaitTimeout() {
        return inProgressWaitTimeout;
    }

    public Duration inProgressPollInterval() {
        return inProgressPollInterval;
    }
}
