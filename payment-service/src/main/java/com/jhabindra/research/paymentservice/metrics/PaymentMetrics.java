package com.jhabindra.research.paymentservice.metrics;

import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.resilience.ResilienceComponents;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class PaymentMetrics {

    private final MeterRegistry registry;
    private final AtomicLong activeRequests = new AtomicLong();
    private final Counter successfulPayments;
    private final Counter fraudRejections;
    private final Counter paymentEventsPublished;
    private final Counter paymentEventPublicationFailures;
    private final Timer paymentLatency;
    private final Timer fraudClientLatency;
    private final DistributionSummary fraudCallsPerPayment;
    private final DistributionSummary retriesPerPayment;
    private final DistributionSummary retryAmplificationFactor;
    private final Counter idempotencyLookups;
    private final Counter idempotencyLookupHits;
    private final Counter idempotencyReservationsNew;
    private final Counter idempotencyReservationConflicts;
    private final Counter idempotencyReservationFailures;
    private final Counter idempotencyCompletedReplays;
    private final Counter idempotencyFingerprintConflicts;
    private final Counter idempotencyInProgressEncounters;
    private final Counter idempotencyFailedReservations;
    private final Counter idempotencyStaleReservations;
    private final Counter idempotencyDuplicateExecutions;
    private final Counter idempotencyPreventedDuplicateExecutions;
    private final Counter paymentRecordsCreated;
    private final Timer idempotencyLookupLatency;
    private final Timer idempotencyReservationLatency;
    private final Timer idempotencyConcurrentWaitDuration;
    private final ConcurrentHashMap<String, Counter> requestCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<ErrorCategory, Counter> errorCounters = new ConcurrentHashMap<>();

    public PaymentMetrics(
            MeterRegistry registry,
            PoolingHttpClientConnectionManager connectionManager,
            ResilienceComponents resilienceComponents) {
        this.registry = registry;
        this.successfulPayments = Counter.builder("payment.requests.success.total")
                .description("Successful payment requests")
                .register(registry);
        this.fraudRejections = Counter.builder("payment.requests.fraud_rejected.total")
                .description("Payments rejected by a legitimate fraud decision")
                .register(registry);
        this.paymentEventsPublished = Counter.builder("payment.events.published.total")
                .description("Payment completed events published to Kafka")
                .register(registry);
        this.paymentEventPublicationFailures = Counter.builder("payment.events.publication.failures.total")
                .description("Payment completed events that failed to publish")
                .register(registry);
        this.paymentLatency = Timer.builder("payment.latency")
                .description("End-to-end payment request latency")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
        this.fraudClientLatency = Timer.builder("payment.fraud.client.latency")
                .description("Payment Service client-side Fraud Service latency per attempt")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
        this.fraudCallsPerPayment = DistributionSummary.builder("payment.fraud.calls.per_payment")
                .description("Fraud Service attempts per logical payment request")
                .register(registry);
        this.retriesPerPayment = DistributionSummary.builder("payment.retries.per_payment")
                .description("Retries per logical payment request")
                .register(registry);
        this.retryAmplificationFactor = DistributionSummary.builder("payment.retry.amplification.factor")
                .description("Fraud calls divided by logical payment requests")
                .register(registry);
        this.idempotencyLookups = Counter.builder("payment.idempotency.lookups.total")
                .description("Idempotency lookups performed")
                .register(registry);
        this.idempotencyLookupHits = Counter.builder("payment.idempotency.lookup.hits.total")
                .description("Idempotency lookups that found an existing record")
                .register(registry);
        this.idempotencyReservationsNew = Counter.builder("payment.idempotency.reservations.new.total")
                .description("New idempotency reservations created")
                .register(registry);
        this.idempotencyReservationConflicts = Counter.builder("payment.idempotency.reservations.conflicts.total")
                .description("Idempotency reservation conflicts")
                .register(registry);
        this.idempotencyReservationFailures = Counter.builder("payment.idempotency.reservations.failures.total")
                .description("Idempotency reservation failures")
                .register(registry);
        this.idempotencyCompletedReplays = Counter.builder("payment.idempotency.responses.completed_replays.total")
                .description("Completed response replays")
                .register(registry);
        this.idempotencyFingerprintConflicts = Counter.builder("payment.idempotency.fingerprints.conflicts.total")
                .description("Fingerprint conflicts")
                .register(registry);
        this.idempotencyInProgressEncounters = Counter.builder("payment.idempotency.in_progress.encounters.total")
                .description("In-progress encounters")
                .register(registry);
        this.idempotencyFailedReservations = Counter.builder("payment.idempotency.failed.reservations.total")
                .description("Failed idempotency reservations")
                .register(registry);
        this.idempotencyStaleReservations = Counter.builder("payment.idempotency.stale.reservations.total")
                .description("Stale idempotency reservations")
                .register(registry);
        this.idempotencyDuplicateExecutions = Counter.builder("payment.idempotency.duplicate.executions.total")
                .description("Duplicate executions observed")
                .register(registry);
        this.idempotencyPreventedDuplicateExecutions = Counter.builder("payment.idempotency.prevented.duplicate.executions.total")
                .description("Prevented duplicate executions")
                .register(registry);
        this.paymentRecordsCreated = Counter.builder("payment.records.created.total")
                .description("Persisted payment records created")
                .register(registry);
        this.idempotencyLookupLatency = Timer.builder("payment.idempotency.lookup.latency")
                .description("Idempotency lookup latency")
                .register(registry);
        this.idempotencyReservationLatency = Timer.builder("payment.idempotency.reservation.latency")
                .description("Atomic reservation latency")
                .register(registry);
        this.idempotencyConcurrentWaitDuration = Timer.builder("payment.idempotency.concurrent.wait.duration")
                .description("Concurrent wait duration while waiting for ownership")
                .register(registry);

        Gauge.builder("payment.requests.active", activeRequests, AtomicLong::get)
                .description("Payment requests currently being processed")
                .register(registry);

        Gauge.builder("payment.httpclient.pool.leased", connectionManager,
                        manager -> manager.getTotalStats().getLeased())
                .register(registry);
        Gauge.builder("payment.httpclient.pool.available", connectionManager,
                        manager -> manager.getTotalStats().getAvailable())
                .register(registry);
        Gauge.builder("payment.httpclient.pool.pending", connectionManager,
                        manager -> manager.getTotalStats().getPending())
                .register(registry);
        Gauge.builder("payment.httpclient.pool.max", connectionManager,
                        manager -> manager.getTotalStats().getMax())
                .register(registry);

        CircuitBreaker circuitBreaker = resilienceComponents.circuitBreaker();
        Gauge.builder("payment.circuitbreaker.state", circuitBreaker,
                        cb -> cb.getState().ordinal())
                .description("Circuit-breaker state ordinal")
                .register(registry);
        Gauge.builder("payment.circuitbreaker.failure.rate", circuitBreaker,
                        cb -> cb.getMetrics().getFailureRate())
                .register(registry);
        Gauge.builder("payment.circuitbreaker.slow.call.rate", circuitBreaker,
                        cb -> cb.getMetrics().getSlowCallRate())
                .register(registry);
        Gauge.builder("payment.circuitbreaker.successful.calls", circuitBreaker,
                        cb -> cb.getMetrics().getNumberOfSuccessfulCalls())
                .register(registry);
        Gauge.builder("payment.circuitbreaker.failed.calls", circuitBreaker,
                        cb -> cb.getMetrics().getNumberOfFailedCalls())
                .register(registry);
        Gauge.builder("payment.circuitbreaker.slow.calls", circuitBreaker,
                        cb -> cb.getMetrics().getNumberOfSlowCalls())
                .register(registry);
        Gauge.builder("payment.circuitbreaker.rejected.calls", circuitBreaker,
                        cb -> cb.getMetrics().getNumberOfNotPermittedCalls())
                .register(registry);

        Bulkhead bulkhead = resilienceComponents.bulkhead();
        Gauge.builder("payment.bulkhead.available.capacity", bulkhead,
                        bh -> bh.getMetrics().getAvailableConcurrentCalls())
                .register(registry);
        Gauge.builder("payment.bulkhead.active.calls", bulkhead,
                        bh -> bh.getMetrics().getMaxAllowedConcurrentCalls()
                                - bh.getMetrics().getAvailableConcurrentCalls())
                .register(registry);
        Gauge.builder("payment.bulkhead.queue.depth", bulkhead, bh -> 0)
                .description("Semaphore bulkhead has no queue; value is always 0")
                .register(registry);
    }

    public void requestReceived(ResilienceMode mode) {
        activeRequests.incrementAndGet();
        requestCounters.computeIfAbsent(mode.name(), key -> Counter.builder("payment.requests.total")
                        .tag("resilience_mode", key)
                        .register(registry))
                .increment();
    }

    public void requestFinished(long elapsedMs, int fraudCalls, int retries) {
        activeRequests.decrementAndGet();
        paymentLatency.record(Duration.ofMillis(elapsedMs));
        fraudCallsPerPayment.record(fraudCalls);
        retriesPerPayment.record(retries);
        retryAmplificationFactor.record(Math.max(1, fraudCalls));
    }

    public void success() {
        successfulPayments.increment();
    }

    public void fraudRejected() {
        fraudRejections.increment();
    }

    public void recordEventPublicationSuccess() {
        paymentEventsPublished.increment();
    }

    public void recordEventPublicationFailure() {
        paymentEventPublicationFailures.increment();
    }

    public void error(ErrorCategory category) {
        errorCounters.computeIfAbsent(category, key -> Counter.builder(metricName(key))
                        .tag("error_category", key.name())
                        .register(registry))
                .increment();
    }

    public void recordFraudClientLatency(long elapsedMs) {
        fraudClientLatency.record(Duration.ofMillis(elapsedMs));
    }

    public void idempotencyLookup() {
        idempotencyLookups.increment();
    }

    public void idempotencyLookupHit() {
        idempotencyLookupHits.increment();
    }

    public void idempotencyReservationCreated() {
        idempotencyReservationsNew.increment();
    }

    public void idempotencyReservationConflict() {
        idempotencyReservationConflicts.increment();
    }

    public void idempotencyReservationFailure() {
        idempotencyReservationFailures.increment();
    }

    public void idempotencyCompletedReplay() {
        idempotencyCompletedReplays.increment();
    }

    public void idempotencyFingerprintConflict() {
        idempotencyFingerprintConflicts.increment();
    }

    public void idempotencyInProgressEncounter() {
        idempotencyInProgressEncounters.increment();
    }

    public void idempotencyFailedReservation() {
        idempotencyFailedReservations.increment();
    }

    public void idempotencyStaleReservation() {
        idempotencyStaleReservations.increment();
    }

    public void idempotencyDuplicateExecution() {
        idempotencyDuplicateExecutions.increment();
    }

    public void idempotencyPreventedDuplicateExecution() {
        idempotencyPreventedDuplicateExecutions.increment();
    }

    public void recordIdempotencyLookupLatency(long elapsedMs) {
        idempotencyLookupLatency.record(Duration.ofMillis(elapsedMs));
    }

    public void recordIdempotencyReservationLatency(long elapsedMs) {
        idempotencyReservationLatency.record(Duration.ofMillis(elapsedMs));
    }

    public void recordIdempotencyConcurrentWaitDuration(long elapsedMs) {
        idempotencyConcurrentWaitDuration.record(Duration.ofMillis(elapsedMs));
    }

    public void paymentRecordCreated() {
        paymentRecordsCreated.increment();
    }

    private String metricName(ErrorCategory category) {
        return switch (category) {
            case DOWNSTREAM_HTTP_5XX -> "payment.downstream.http_5xx.total";
            case CONNECTION_REFUSED -> "payment.downstream.connection_refused.total";
            case CONNECTION_ACQUISITION_TIMEOUT -> "payment.downstream.connection_acquisition_timeout.total";
            case CONNECT_TIMEOUT, RESPONSE_TIMEOUT -> "payment.downstream.timeouts.total";
            case CIRCUIT_OPEN -> "payment.resilience.circuit_open.rejections.total";
            case BULKHEAD_REJECTED -> "payment.resilience.bulkhead.rejections.total";
            default -> "payment.errors.total";
        };
    }
}
