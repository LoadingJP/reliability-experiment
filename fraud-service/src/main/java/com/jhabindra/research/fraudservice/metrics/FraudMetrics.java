package com.jhabindra.research.fraudservice.metrics;

import com.jhabindra.research.fraudservice.model.FraudMode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Self-reported Fraud Service metrics. Deliberately scoped to server-side
 * measurements only: request counts by mode/outcome, injected-error and
 * injected-delay counts, in-flight gauge, and actual handler duration.
 *
 * <p>Client-side measurements -- connection acquisition time, queueing time,
 * observed round-trip latency -- are NOT recorded here. Those belong to the
 * Payment Service's own instrumentation of its HTTP client, so that
 * server-observed and client-observed latency can be compared to localize
 * where time is spent, rather than conflated into a single number.
 *
 * <p>Tomcat thread-pool metrics ({@code tomcat.threads.busy}, {@code
 * tomcat.threads.current}, {@code tomcat.threads.config.max}) are exposed by
 * Spring Boot's built-in Tomcat metrics binder (enabled via {@code
 * server.tomcat.mbeanregistry.enabled=true} in application.yml) rather than
 * reimplemented here.
 */
@Component
public class FraudMetrics {

    private final MeterRegistry registry;
    private final Counter requestsApproved;
    private final Counter requestsRejected;
    private final AtomicLong inFlight = new AtomicLong();
    private final ConcurrentHashMap<String, Counter> requestCountersByModeOutcome = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<FraudMode, Counter> injectedErrorByMode = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<FraudMode, Counter> injectedDelayByMode = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Timer> latencyByModeOutcome = new ConcurrentHashMap<>();

    public FraudMetrics(MeterRegistry registry) {
        this.registry = registry;

        this.requestsApproved = Counter.builder("fraud.requests.total")
                .tag("decision", "approve")
                .description("Total fraud check requests resulting in an APPROVE decision")
                .register(registry);
        this.requestsRejected = Counter.builder("fraud.requests.total")
                .tag("decision", "reject")
                .description("Total fraud check requests resulting in a REJECT decision")
                .register(registry);

        Gauge.builder("fraud.requests.inflight", inFlight, AtomicLong::get)
                .description("Fraud requests currently being processed")
                .register(registry);
    }

    /** Increments the received-request counter, tagged by fault mode. */
    public void requestReceived(FraudMode mode) {
        inFlight.incrementAndGet();
        requestCountersByModeOutcome
                .computeIfAbsent("received." + mode.name(), key -> Counter.builder("fraud.requests.received")
                        .tag("mode", mode.name())
                        .register(registry))
                .increment();
        // A delay is injected for every mode except NORMAL (see FraudMode Javadoc).
        if (mode != FraudMode.NORMAL) {
            injectedDelayByMode
                    .computeIfAbsent(mode, m -> Counter.builder("fraud.fault.delay.injected")
                            .tag("mode", m.name())
                            .description("Requests that received an injected (non-baseline) delay, by mode")
                            .register(registry))
                    .increment();
        }
    }

    /** Records a completed request's outcome and measured handler duration, tagged by mode and outcome. */
    public void requestCompleted(FraudMode mode, String outcome, long elapsedMs) {
        latencyByModeOutcome
                .computeIfAbsent(mode.name() + "." + outcome, key -> Timer.builder("fraud.processing.latency")
                        .tag("mode", mode.name())
                        .tag("outcome", outcome)
                        .description("Server-side fraud check handler duration")
                        .publishPercentiles(0.5, 0.95, 0.99)
                        .publishPercentileHistogram(true)
                        .register(registry))
                .record(Duration.ofMillis(elapsedMs));
    }

    /** Increments the injected-5xx counter, tagged by fault mode. */
    public void injectedError(FraudMode mode) {
        injectedErrorByMode
                .computeIfAbsent(mode, m -> Counter.builder("fraud.fault.error.injected")
                        .tag("mode", m.name())
                        .description("Requests that received an injected error response, by mode")
                        .register(registry))
                .increment();
    }

    public void approved() {
        requestsApproved.increment();
    }

    public void rejected() {
        requestsRejected.increment();
    }

    /** Decrements the in-flight gauge. Call exactly once per request, on every exit path (success, error, or interruption). */
    public void requestFinished() {
        inFlight.decrementAndGet();
    }

    public long inFlightCount() {
        return inFlight.get();
    }
}
