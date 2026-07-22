package com.jhabindra.research.paymentservice.idempotency;

import com.jhabindra.research.paymentservice.model.PaymentResponse;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRecord;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class IdempotencyReservationService {

    private final IdempotencyRepository idempotencyRepository;

    public IdempotencyReservationService(IdempotencyRepository idempotencyRepository) {
        this.idempotencyRepository = idempotencyRepository;
    }

    @Transactional
    public IdempotencyDecision beginAtomic(
            String idempotencyKey,
            String fingerprint,
            String ownerToken,
            Instant expiresAt) {
        Instant now = Instant.now();
        return idempotencyRepository.findByIdempotencyKey(idempotencyKey)
                .map(existing -> {
                    if (requiresWriteLock(existing, fingerprint, now)) {
                        return idempotencyRepository.findByIdempotencyKeyForUpdate(idempotencyKey)
                                .map(locked -> decideForExisting(locked, fingerprint, ownerToken, expiresAt, now))
                                .orElseGet(() -> createReservation(idempotencyKey, fingerprint, ownerToken, expiresAt));
                    }
                    return decideForExisting(existing, fingerprint, ownerToken, expiresAt, now);
                })
                .orElseGet(() -> createReservation(idempotencyKey, fingerprint, ownerToken, expiresAt));
    }

    @Transactional
    public boolean completeOwnedReservation(
            String idempotencyKey,
            String ownerToken,
            PaymentResponse response,
            IdempotencyMode mode,
            IdempotencyStatus terminalStatus,
            String failureReason) {
        return idempotencyRepository.findByIdempotencyKeyForUpdate(idempotencyKey)
                .filter(record -> ownerToken.equals(record.getOwnerToken()))
                .filter(record -> record.getStatus() == IdempotencyStatus.IN_PROGRESS)
                .map(record -> {
                    record.setStatus(terminalStatus);
                    record.setCompletedAt(Instant.now());
                    record.setExpiresAt(null);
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
                    idempotencyRepository.save(record);
                    return true;
                })
                .orElse(false);
    }

    private IdempotencyDecision decideForExisting(
            IdempotencyRecord existing,
            String fingerprint,
            String ownerToken,
            Instant expiresAt,
            Instant now) {
        if (!existing.getFingerprint().equals(fingerprint)) {
            return IdempotencyDecision.conflict(existing, "PAYLOAD_MISMATCH");
        }
        if (existing.getStatus() == IdempotencyStatus.COMPLETED) {
            return IdempotencyDecision.replay(existing);
        }
        if (existing.getStatus() == IdempotencyStatus.FAILED) {
            reserveExisting(existing, ownerToken, expiresAt);
            return IdempotencyDecision.owner(existing, ownerToken, true, true, false, true);
        }
        if (existing.getExpiresAt() != null && !existing.getExpiresAt().isAfter(now)) {
            existing.setStatus(IdempotencyStatus.FAILED);
            existing.setFailureReason("STALE_IN_PROGRESS");
            existing.setCompletedAt(now);
            reserveExisting(existing, ownerToken, expiresAt);
            return IdempotencyDecision.owner(existing, ownerToken, true, true, true, false);
        }
        return IdempotencyDecision.waitForCompletion(existing);
    }

    private boolean requiresWriteLock(IdempotencyRecord existing, String fingerprint, Instant now) {
        if (!existing.getFingerprint().equals(fingerprint)) {
            return false;
        }
        if (existing.getStatus() == IdempotencyStatus.FAILED) {
            return true;
        }
        return existing.getStatus() == IdempotencyStatus.IN_PROGRESS
                && existing.getExpiresAt() != null
                && !existing.getExpiresAt().isAfter(now);
    }

    private IdempotencyDecision createReservation(
            String idempotencyKey,
            String fingerprint,
            String ownerToken,
            Instant expiresAt) {
        IdempotencyRecord reservation = new IdempotencyRecord(
                idempotencyKey,
                fingerprint,
                IdempotencyMode.ATOMIC,
                IdempotencyStatus.IN_PROGRESS,
                ownerToken,
                expiresAt);
        idempotencyRepository.saveAndFlush(reservation);
        return IdempotencyDecision.owner(reservation, ownerToken, false, true, false, false);
    }

    private void reserveExisting(IdempotencyRecord record, String ownerToken, Instant expiresAt) {
        record.setStatus(IdempotencyStatus.IN_PROGRESS);
        record.setOwnerToken(ownerToken);
        record.setExpiresAt(expiresAt);
        record.setCompletedAt(null);
        record.setFailureReason(null);
        record.clearStoredResponse();
        idempotencyRepository.saveAndFlush(record);
    }
}
