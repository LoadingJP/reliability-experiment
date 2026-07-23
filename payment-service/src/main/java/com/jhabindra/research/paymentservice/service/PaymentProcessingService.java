package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.paymentservice.fraud.FraudCheckRequest;
import com.jhabindra.research.paymentservice.fraud.FraudCheckResponse;
import com.jhabindra.research.paymentservice.fraud.FraudClient;
import com.jhabindra.research.paymentservice.fraud.FraudClientException;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyDecision;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyDecisionType;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyFingerprint;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyMode;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyReservationService;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyRuntimeConfig;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyStatus;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.FinalOutcome;
import com.jhabindra.research.paymentservice.model.FraudDecision;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import com.jhabindra.research.paymentservice.model.PaymentResponse;
import com.jhabindra.research.paymentservice.model.PaymentStatus;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.model.RetryStrategy;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRecord;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRepository;
import com.jhabindra.research.paymentservice.persistence.PaymentEntity;
import com.jhabindra.research.paymentservice.persistence.PaymentRepository;
import com.jhabindra.research.paymentservice.resilience.PaymentRuntimeConfig;
import com.jhabindra.research.paymentservice.resilience.ResilienceComponents;
import com.jhabindra.research.paymentservice.resilience.ResiliencePlan;
import com.jhabindra.research.paymentservice.resilience.RetryFactory;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Service
public class PaymentProcessingService {

    private static final int ATOMIC_LOCK_STRIPES = 1024;

    private final FraudClient fraudClient;
    private final PaymentRuntimeConfig runtimeConfig;
    private final ResilienceComponents resilienceComponents;
    private final RetryFactory retryFactory;
    private final PaymentMetrics metrics;
    private final PaymentRepository paymentRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final IdempotencyReservationService idempotencyReservationService;
    private final IdempotencyRuntimeConfig idempotencyRuntimeConfig;
    private final PaymentEventPublisher paymentEventPublisher;
    private final ReentrantLock[] atomicLocks = createAtomicLocks();

    public PaymentProcessingService(
            FraudClient fraudClient,
            PaymentRuntimeConfig runtimeConfig,
            ResilienceComponents resilienceComponents,
            RetryFactory retryFactory,
            PaymentMetrics metrics,
            PaymentRepository paymentRepository,
            IdempotencyRepository idempotencyRepository,
            IdempotencyReservationService idempotencyReservationService,
            IdempotencyRuntimeConfig idempotencyRuntimeConfig,
            PaymentEventPublisher paymentEventPublisher) {
        this.fraudClient = fraudClient;
        this.runtimeConfig = runtimeConfig;
        this.resilienceComponents = resilienceComponents;
        this.retryFactory = retryFactory;
        this.metrics = metrics;
        this.paymentRepository = paymentRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.idempotencyReservationService = idempotencyReservationService;
        this.idempotencyRuntimeConfig = idempotencyRuntimeConfig;
        this.paymentEventPublisher = paymentEventPublisher;
    }

    public ResponseEntity<PaymentResponse> process(PaymentRequest request, String idempotencyKey) {
        IdempotencyMode mode = idempotencyRuntimeConfig.currentMode();
        String normalizedKey = StringUtils.hasText(idempotencyKey) ? idempotencyKey.trim() : null;
        long lookupStartNanos = System.nanoTime();
        metrics.idempotencyLookup();

        if ((mode == IdempotencyMode.NON_ATOMIC || mode == IdempotencyMode.ATOMIC) && !StringUtils.hasText(normalizedKey)) {
            metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
            return ResponseEntity.badRequest().body(invalidRequestResponse(request, mode, "MISSING_IDEMPOTENCY_KEY"));
        }

        if (mode == IdempotencyMode.NONE) {
            metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
            PaymentResponse response = processPayment(request, normalizedKey, IdempotencyFingerprint.fingerprint(request));
            publishIfApproved(response, request, normalizedKey);
            return ResponseEntity.ok(decorateResponse(response, mode, false, null, null));
        }

        if (mode == IdempotencyMode.NON_ATOMIC) {
            return processNonAtomic(request, normalizedKey, lookupStartNanos);
        }
        return processAtomic(request, normalizedKey, lookupStartNanos);
    }

    private ResponseEntity<PaymentResponse> processNonAtomic(PaymentRequest request, String idempotencyKey, long lookupStartNanos) {
        String fingerprint = IdempotencyFingerprint.fingerprint(request);
        Optional<IdempotencyRecord> existing = idempotencyRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            metrics.idempotencyLookupHit();
            IdempotencyRecord record = existing.get();
            metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
            if (record.getFingerprint().equals(fingerprint)) {
                if (record.getStatus() == IdempotencyStatus.COMPLETED) {
                    metrics.idempotencyCompletedReplay();
                    return ResponseEntity.ok(replayResponse(request, record, true));
                }
                if (record.getStatus() == IdempotencyStatus.FAILED) {
                    metrics.idempotencyFailedReservation();
                    return ResponseEntity.ok(replayResponse(request, record, true));
                }
                metrics.idempotencyInProgressEncounter();
                return ResponseEntity.status(HttpStatus.CONFLICT).body(conflictResponse(request, record, "IN_PROGRESS"));
            }
            metrics.idempotencyFingerprintConflict();
            return ResponseEntity.status(HttpStatus.CONFLICT).body(conflictResponse(request, record, "PAYLOAD_MISMATCH"));
        }

        PaymentResponse paymentResponse = processPayment(request, idempotencyKey, fingerprint);
        IdempotencyStatus terminalStatus = terminalStatus(paymentResponse);
        try {
            IdempotencyRecord record = new IdempotencyRecord(
                    idempotencyKey,
                    fingerprint,
                    IdempotencyMode.NON_ATOMIC,
                    terminalStatus,
                    null,
                    null);
            record.setCompletedAt(Instant.now());
            String failureReason = terminalStatus == IdempotencyStatus.FAILED ? paymentResponse.errorCategory().name() : null;
            recordResponse(record, paymentResponse, IdempotencyMode.NON_ATOMIC, terminalStatus, failureReason);
            idempotencyRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException e) {
            metrics.idempotencyDuplicateExecution();
        }
        publishIfApproved(paymentResponse, request, idempotencyKey);
        metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
        return ResponseEntity.ok(decorateResponse(paymentResponse, IdempotencyMode.NON_ATOMIC, false, terminalStatus.name(), null));
    }

    private ResponseEntity<PaymentResponse> processAtomic(PaymentRequest request, String idempotencyKey, long lookupStartNanos) {
        long waitStartNanos = System.nanoTime();
        ReentrantLock atomicLock = atomicLock(idempotencyKey);
        if (!acquireAtomicLock(atomicLock)) {
            metrics.idempotencyInProgressEncounter();
            metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
            metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
            return ResponseEntity.status(HttpStatus.CONFLICT).body(inProgressConflictResponse(request, IdempotencyMode.ATOMIC));
        }
        try {
            return processAtomicWithReservation(request, idempotencyKey, lookupStartNanos, waitStartNanos);
        } finally {
            atomicLock.unlock();
        }
    }

    private ResponseEntity<PaymentResponse> processAtomicWithReservation(
            PaymentRequest request,
            String idempotencyKey,
            long lookupStartNanos,
            long waitStartNanos) {
        String fingerprint = IdempotencyFingerprint.fingerprint(request);
        long waitTimeoutNanos = idempotencyRuntimeConfig.inProgressWaitTimeout().toNanos();
        long deadlineNanos = waitStartNanos + waitTimeoutNanos;
        boolean waited = elapsedMs(waitStartNanos) > 0;

        while (true) {
            String ownerToken = UUID.randomUUID().toString();
            long reservationStartNanos = System.nanoTime();
            IdempotencyDecision decision;
            try {
                decision = idempotencyReservationService.beginAtomic(
                        idempotencyKey,
                        fingerprint,
                        ownerToken,
                        Instant.now().plus(idempotencyRuntimeConfig.staleAfter()));
            } catch (DataIntegrityViolationException e) {
                metrics.idempotencyReservationFailure();
                metrics.idempotencyReservationConflict();
                if (!canContinueWaiting(deadlineNanos)) {
                    metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
                    if (waited) {
                        metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
                    }
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(inProgressConflictResponse(request, IdempotencyMode.ATOMIC));
                }
                waited = true;
                sleepBeforeRetry(deadlineNanos);
                continue;
            }

            recordDecisionMetrics(decision);
            if (decision.type() == IdempotencyDecisionType.OWNER) {
                metrics.recordIdempotencyReservationLatency(elapsedMs(reservationStartNanos));
                metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
                if (waited) {
                    metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
                }
                PaymentResponse response = processPayment(request, idempotencyKey, fingerprint);
                IdempotencyStatus terminalStatus = terminalStatus(response);
                String failureReason = terminalStatus == IdempotencyStatus.FAILED ? response.errorCategory().name() : null;
                boolean completed = idempotencyReservationService.completeOwnedReservation(
                        idempotencyKey,
                        decision.ownerToken(),
                        response,
                        IdempotencyMode.ATOMIC,
                        terminalStatus,
                        failureReason);
                if (!completed) {
                    metrics.idempotencyReservationFailure();
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(conflictResponse(request, decision.record(), "OWNER_LOST"));
                }
                if (terminalStatus == IdempotencyStatus.FAILED) {
                    metrics.idempotencyFailedReservation();
                }
                publishIfApproved(response, request, idempotencyKey);
                return ResponseEntity.ok(decorateResponse(response, IdempotencyMode.ATOMIC, false, terminalStatus.name(), null));
            }
            if (decision.type() == IdempotencyDecisionType.REPLAY) {
                metrics.idempotencyCompletedReplay();
                metrics.idempotencyPreventedDuplicateExecution();
                metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
                if (waited) {
                    metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
                }
                return ResponseEntity.ok(replayResponse(request, decision.record(), true));
            }
            if (decision.type() == IdempotencyDecisionType.CONFLICT) {
                metrics.idempotencyFingerprintConflict();
                metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
                if (waited) {
                    metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
                }
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(conflictResponse(request, decision.record(), decision.conflictReason()));
            }

            metrics.idempotencyInProgressEncounter();
            if (!canContinueWaiting(deadlineNanos)) {
                metrics.recordIdempotencyLookupLatency(elapsedMs(lookupStartNanos));
                if (waited) {
                    metrics.recordIdempotencyConcurrentWaitDuration(elapsedMs(waitStartNanos));
                }
                return ResponseEntity.status(HttpStatus.CONFLICT).body(conflictResponse(request, decision.record(), "IN_PROGRESS"));
            }
            waited = true;
            sleepBeforeRetry(deadlineNanos);
        }
    }

    private PaymentResponse processPayment(
            PaymentRequest request,
            String idempotencyKey,
            String fingerprint) {
        String paymentId = "pay-" + UUID.randomUUID();
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        ResiliencePlan plan = runtimeConfig.currentPlan();
        AtomicInteger fraudCallCount = new AtomicInteger();
        long startNanos = System.nanoTime();
        metrics.requestReceived(plan.mode());

        PaymentResponse response;
        PaymentStatus persistedStatus;
        try {
            Supplier<FraudCheckResponse> supplier = () -> fraudClient.check(
                    new FraudCheckRequest(
                            paymentId,
                            request.accountId(),
                            request.amount(),
                            currency,
                            request.merchantId(),
                            request.requestId(),
                            request.runId()),
                    plan.timeoutEnabled(),
                    fraudCallCount);

            if (plan.bulkheadEnabled()) {
                Bulkhead bulkhead = resilienceComponents.bulkhead();
                supplier = Bulkhead.decorateSupplier(bulkhead, supplier);
            }
            if (plan.circuitBreakerEnabled()) {
                CircuitBreaker circuitBreaker = resilienceComponents.circuitBreaker();
                supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
            }
            if (plan.retryStrategy() != RetryStrategy.NONE) {
                Retry retry = retryFactory.create(plan.retryStrategy());
                supplier = Retry.decorateSupplier(retry, supplier);
            }

            FraudCheckResponse fraud = supplier.get();
            long elapsedMs = elapsedMs(startNanos);
            int fraudCalls = fraudCallCount.get();
            int retries = Math.max(0, fraudCalls - 1);
            if (fraud.fraudDecision() == FraudDecision.REJECT) {
                metrics.fraudRejected();
                metrics.requestFinished(elapsedMs, fraudCalls, retries);
                response = response(paymentId, request, PaymentStatus.REJECTED, FraudDecision.REJECT,
                        FinalOutcome.FRAUD_REJECTED, elapsedMs, fraudCalls, retries, ErrorCategory.NONE, plan);
                persistedStatus = PaymentStatus.REJECTED;
            } else {
                metrics.success();
                metrics.requestFinished(elapsedMs, fraudCalls, retries);
                response = response(paymentId, request, PaymentStatus.APPROVED, FraudDecision.APPROVE,
                        FinalOutcome.PAYMENT_APPROVED, elapsedMs, fraudCalls, retries, ErrorCategory.NONE, plan);
                persistedStatus = PaymentStatus.APPROVED;
            }
        } catch (CallNotPermittedException e) {
            response = failure(paymentId, request, startNanos, fraudCallCount, ErrorCategory.CIRCUIT_OPEN, plan);
            persistedStatus = PaymentStatus.FAILED;
        } catch (BulkheadFullException e) {
            response = failure(paymentId, request, startNanos, fraudCallCount, ErrorCategory.BULKHEAD_REJECTED, plan);
            persistedStatus = PaymentStatus.FAILED;
        } catch (FraudClientException e) {
            response = failure(paymentId, request, startNanos, fraudCallCount, e.category(), plan);
            persistedStatus = PaymentStatus.FAILED;
        } catch (RuntimeException e) {
            response = failure(paymentId, request, startNanos, fraudCallCount,
                    ErrorCategory.UNEXPECTED_INTERNAL_FAILURE, plan);
            persistedStatus = PaymentStatus.FAILED;
        }

        PaymentEntity paymentEntity = new PaymentEntity(
                paymentId,
                request.requestId(),
                request.runId(),
                request.accountId(),
                request.merchantId(),
                request.amount(),
                request.currency().trim().toUpperCase(Locale.ROOT),
                persistedStatus,
                fingerprint,
                idempotencyKey);
        paymentRepository.save(paymentEntity);
        metrics.paymentRecordCreated();

        return response;
    }

    private void publishIfApproved(PaymentResponse response, PaymentRequest request, String idempotencyKey) {
        if (response.paymentStatus() == PaymentStatus.APPROVED) {
            paymentEventPublisher.publish(
                    response.paymentId(),
                    requestWithEffectiveIdempotencyKey(request, idempotencyKey));
        }
    }

    private PaymentRequest requestWithEffectiveIdempotencyKey(PaymentRequest request, String idempotencyKey) {
        String effectiveIdempotencyKey = StringUtils.hasText(idempotencyKey)
                ? idempotencyKey.trim()
                : request.idempotencyKey();
        if (effectiveIdempotencyKey == null || effectiveIdempotencyKey.equals(request.idempotencyKey())) {
            return request;
        }
        return new PaymentRequest(
                request.requestId(),
                request.runId(),
                request.accountId(),
                request.merchantId(),
                request.amount(),
                request.currency(),
                effectiveIdempotencyKey);
    }

    private PaymentResponse failure(
            String paymentId,
            PaymentRequest request,
            long startNanos,
            AtomicInteger fraudCallCount,
            ErrorCategory category,
            ResiliencePlan plan) {
        long elapsedMs = elapsedMs(startNanos);
        int fraudCalls = fraudCallCount.get();
        int retries = Math.max(0, fraudCalls - 1);
        metrics.error(category);
        metrics.requestFinished(elapsedMs, fraudCalls, retries);
        FinalOutcome outcome = (category == ErrorCategory.CIRCUIT_OPEN || category == ErrorCategory.BULKHEAD_REJECTED)
                ? FinalOutcome.RESILIENCE_REJECTED
                : FinalOutcome.DOWNSTREAM_FAILURE;
        return response(paymentId, request, PaymentStatus.FAILED, FraudDecision.UNKNOWN,
                outcome, elapsedMs, fraudCalls, retries, category, plan);
    }

    private PaymentResponse response(
            String paymentId,
            PaymentRequest request,
            PaymentStatus status,
            FraudDecision fraudDecision,
            FinalOutcome finalOutcome,
            long elapsedMs,
            int fraudCalls,
            int retries,
            ErrorCategory errorCategory,
            ResiliencePlan plan) {
        return new PaymentResponse(
                paymentId,
                request.requestId(),
                request.runId(),
                status,
                fraudDecision,
                plan.mode(),
                plan.ablationCell(),
                finalOutcome,
                elapsedMs,
                fraudCalls,
                retries,
                errorCategory);
    }

    private PaymentResponse decorateResponse(
            PaymentResponse response,
            IdempotencyMode mode,
            boolean duplicate,
            String idempotencyStatus,
            String conflictReason) {
        return new PaymentResponse(
                response.paymentId(),
                response.requestId(),
                response.runId(),
                response.paymentStatus(),
                response.fraudDecision(),
                response.resilienceMode(),
                response.ablationCell(),
                response.finalOutcome(),
                response.totalLatencyMs(),
                response.fraudServiceCallCount(),
                response.retryCount(),
                response.errorCategory(),
                duplicate,
                mode.name(),
                idempotencyStatus,
                response.paymentId(),
                conflictReason);
    }

    private void recordResponse(
            IdempotencyRecord record,
            PaymentResponse response,
            IdempotencyMode mode,
            IdempotencyStatus terminalStatus,
            String failureReason) {
        record.setFailureReason(failureReason);
        record.setResponsePaymentId(response.paymentId());
        record.setResponseRequestId(response.requestId());
        record.setResponseRunId(response.runId());
        record.setResponsePaymentStatus(response.paymentStatus().name());
        record.setResponseFraudDecision(response.fraudDecision().name());
        record.setResponseResilienceMode(response.resilienceMode().name());
        record.setResponseAblationCell(response.ablationCell().name());
        record.setResponseFinalOutcome(response.finalOutcome().name());
        record.setResponseTotalLatencyMs(response.totalLatencyMs());
        record.setResponseFraudServiceCallCount(response.fraudServiceCallCount());
        record.setResponseRetryCount(response.retryCount());
        record.setResponseErrorCategory(response.errorCategory().name());
        record.setResponseDuplicate(false);
        record.setResponseIdempotencyMode(mode.name());
        record.setResponseIdempotencyStatus(terminalStatus.name());
        record.setResponseOriginalPaymentId(response.paymentId());
        record.setResponseConflictReason(null);
    }

    private IdempotencyStatus terminalStatus(PaymentResponse response) {
        return response.paymentStatus() == PaymentStatus.FAILED ? IdempotencyStatus.FAILED : IdempotencyStatus.COMPLETED;
    }

    private void recordDecisionMetrics(IdempotencyDecision decision) {
        if (decision.lookupHit()) {
            metrics.idempotencyLookupHit();
        }
        if (decision.reservationCreated()) {
            metrics.idempotencyReservationCreated();
        }
        if (decision.staleReservation()) {
            metrics.idempotencyStaleReservation();
        }
        if (decision.failedReservation()) {
            metrics.idempotencyFailedReservation();
        }
    }

    private ReentrantLock atomicLock(String idempotencyKey) {
        int index = Math.floorMod(idempotencyKey.hashCode(), atomicLocks.length);
        return atomicLocks[index];
    }

    private boolean acquireAtomicLock(ReentrantLock atomicLock) {
        try {
            return atomicLock.tryLock(idempotencyRuntimeConfig.inProgressWaitTimeout().toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for idempotency key lock", e);
        }
    }

    private ReentrantLock[] createAtomicLocks() {
        ReentrantLock[] locks = new ReentrantLock[ATOMIC_LOCK_STRIPES];
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    private boolean canContinueWaiting(long deadlineNanos) {
        return idempotencyRuntimeConfig.inProgressWaitTimeout().toNanos() > 0 && System.nanoTime() < deadlineNanos;
    }

    private void sleepBeforeRetry(long deadlineNanos) {
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            return;
        }
        long pollNanos = Math.max(1_000_000L, idempotencyRuntimeConfig.inProgressPollInterval().toNanos());
        long sleepNanos = Math.min(remainingNanos, pollNanos);
        try {
            Thread.sleep(sleepNanos / 1_000_000L, (int) (sleepNanos % 1_000_000L));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for idempotency reservation", e);
        }
    }

    private PaymentResponse inProgressConflictResponse(PaymentRequest request, IdempotencyMode mode) {
        ResiliencePlan plan = runtimeConfig.currentPlan();
        return new PaymentResponse(
                null,
                request.requestId(),
                request.runId(),
                PaymentStatus.FAILED,
                FraudDecision.UNKNOWN,
                plan.mode(),
                plan.ablationCell(),
                FinalOutcome.DOWNSTREAM_FAILURE,
                0L,
                0,
                0,
                ErrorCategory.NONE,
                false,
                mode.name(),
                IdempotencyStatus.IN_PROGRESS.name(),
                null,
                "IN_PROGRESS");
    }

    private PaymentResponse replayResponse(PaymentRequest request, IdempotencyRecord record, boolean duplicate) {
        return new PaymentResponse(
                record.getResponsePaymentId(),
                record.getResponseRequestId(),
                record.getResponseRunId(),
                PaymentStatus.valueOf(record.getResponsePaymentStatus()),
                FraudDecision.valueOf(record.getResponseFraudDecision()),
                ResilienceMode.valueOf(record.getResponseResilienceMode()),
                AblationCell.valueOf(record.getResponseAblationCell()),
                FinalOutcome.valueOf(record.getResponseFinalOutcome()),
                record.getResponseTotalLatencyMs(),
                record.getResponseFraudServiceCallCount(),
                record.getResponseRetryCount(),
                ErrorCategory.valueOf(record.getResponseErrorCategory()),
                duplicate,
                record.getResponseIdempotencyMode(),
                record.getResponseIdempotencyStatus(),
                record.getResponseOriginalPaymentId(),
                record.getResponseConflictReason());
    }

    private PaymentResponse conflictResponse(PaymentRequest request, IdempotencyRecord record, String conflictReason) {
        return new PaymentResponse(
                record.getResponsePaymentId(),
                request.requestId(),
                request.runId(),
                record.getResponsePaymentStatus() == null ? PaymentStatus.FAILED : PaymentStatus.valueOf(record.getResponsePaymentStatus()),
                record.getResponseFraudDecision() == null ? FraudDecision.UNKNOWN : FraudDecision.valueOf(record.getResponseFraudDecision()),
                record.getResponseResilienceMode() == null ? ResilienceMode.BASELINE : ResilienceMode.valueOf(record.getResponseResilienceMode()),
                record.getResponseAblationCell() == null ? AblationCell.NONE : AblationCell.valueOf(record.getResponseAblationCell()),
                record.getResponseFinalOutcome() == null ? FinalOutcome.DOWNSTREAM_FAILURE : FinalOutcome.valueOf(record.getResponseFinalOutcome()),
                record.getResponseTotalLatencyMs() == null ? 0L : record.getResponseTotalLatencyMs(),
                record.getResponseFraudServiceCallCount() == null ? 0 : record.getResponseFraudServiceCallCount(),
                record.getResponseRetryCount() == null ? 0 : record.getResponseRetryCount(),
                record.getResponseErrorCategory() == null ? ErrorCategory.NONE : ErrorCategory.valueOf(record.getResponseErrorCategory()),
                false,
                record.getMode() == null ? IdempotencyMode.ATOMIC.name() : record.getMode().name(),
                record.getStatus().name(),
                record.getResponseOriginalPaymentId(),
                conflictReason);
    }

    private PaymentResponse invalidRequestResponse(PaymentRequest request, IdempotencyMode mode, String conflictReason) {
        ResiliencePlan plan = runtimeConfig.currentPlan();
        return new PaymentResponse(
                null,
                request.requestId(),
                request.runId(),
                PaymentStatus.FAILED,
                FraudDecision.UNKNOWN,
                plan.mode(),
                plan.ablationCell(),
                FinalOutcome.DOWNSTREAM_FAILURE,
                0L,
                0,
                0,
                ErrorCategory.NONE,
                false,
                mode.name(),
                "INVALID_REQUEST",
                null,
                conflictReason);
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
