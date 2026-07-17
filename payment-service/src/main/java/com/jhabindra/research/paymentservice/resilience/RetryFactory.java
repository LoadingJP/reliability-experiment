package com.jhabindra.research.paymentservice.resilience;

import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import com.jhabindra.research.paymentservice.fraud.FraudClientException;
import com.jhabindra.research.paymentservice.model.RetryStrategy;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RetryFactory {

    private final PaymentServiceProperties properties;
    private final AtomicLong sequence = new AtomicLong();

    public RetryFactory(PaymentServiceProperties properties) {
        this.properties = properties;
    }

    public Retry create(RetryStrategy strategy) {
        PaymentServiceProperties.Retry retry = properties.getRetry();
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(retry.getMaxAttempts())
                .intervalFunction(intervalFunction(strategy, retry))
                .retryOnException(this::isRetryable)
                .build();
        return Retry.of("fraudService-" + strategy + "-" + sequence.incrementAndGet(), config);
    }

    private IntervalFunction intervalFunction(RetryStrategy strategy, PaymentServiceProperties.Retry retry) {
        return switch (strategy) {
            case NONE -> IntervalFunction.of(Duration.ZERO);
            case FIXED -> IntervalFunction.of(retry.getFixedDelay());
            case BACKOFF -> IntervalFunction.ofExponentialBackoff(retry.getInitialDelay(), retry.getMultiplier());
            case BACKOFF_JITTER -> IntervalFunction.ofExponentialRandomBackoff(
                    retry.getInitialDelay(), retry.getMultiplier(), retry.getJitterFactor());
        };
    }

    private boolean isRetryable(Throwable throwable) {
        return throwable instanceof FraudClientException e && e.retryable();
    }
}
