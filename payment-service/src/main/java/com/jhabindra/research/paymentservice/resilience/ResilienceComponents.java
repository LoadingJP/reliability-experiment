package com.jhabindra.research.paymentservice.resilience;

import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import com.jhabindra.research.paymentservice.fraud.FraudClientException;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.stereotype.Component;

@Component
public class ResilienceComponents {

    private final CircuitBreaker circuitBreaker;
    private final Bulkhead bulkhead;

    public ResilienceComponents(PaymentServiceProperties properties) {
        PaymentServiceProperties.CircuitBreaker cb = properties.getCircuitBreaker();
        CircuitBreakerConfig circuitBreakerConfig = CircuitBreakerConfig.custom()
                .slidingWindowType(cb.getSlidingWindowType())
                .slidingWindowSize(cb.getSlidingWindowSize())
                .minimumNumberOfCalls(cb.getMinimumNumberOfCalls())
                .failureRateThreshold(cb.getFailureRateThreshold())
                .slowCallRateThreshold(cb.getSlowCallRateThreshold())
                .slowCallDurationThreshold(cb.getSlowCallDurationThreshold())
                .waitDurationInOpenState(cb.getWaitDurationInOpenState())
                .permittedNumberOfCallsInHalfOpenState(cb.getPermittedNumberOfCallsInHalfOpenState())
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .recordException(this::isCircuitBreakerFailure)
                .build();
        this.circuitBreaker = CircuitBreaker.of("fraudService", circuitBreakerConfig);

        PaymentServiceProperties.Bulkhead bh = properties.getBulkhead();
        BulkheadConfig bulkheadConfig = BulkheadConfig.custom()
                .maxConcurrentCalls(bh.getMaxConcurrentCalls())
                .maxWaitDuration(bh.getMaxWaitDuration())
                .build();
        this.bulkhead = Bulkhead.of("fraudService", bulkheadConfig);
    }

    public CircuitBreaker circuitBreaker() {
        return circuitBreaker;
    }

    public Bulkhead bulkhead() {
        return bulkhead;
    }

    public void resetState() {
        circuitBreaker.reset();
    }

    private boolean isCircuitBreakerFailure(Throwable throwable) {
        if (throwable instanceof FraudClientException e) {
            return e.retryable();
        }
        return false;
    }
}
