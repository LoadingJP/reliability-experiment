package com.jhabindra.research.paymentservice.idempotency;

import com.jhabindra.research.paymentservice.persistence.IdempotencyRecord;

public record IdempotencyDecision(
        IdempotencyDecisionType type,
        IdempotencyRecord record,
        String ownerToken,
        String conflictReason,
        boolean lookupHit,
        boolean reservationCreated,
        boolean staleReservation,
        boolean failedReservation) {

    public static IdempotencyDecision owner(
            IdempotencyRecord record,
            String ownerToken,
            boolean lookupHit,
            boolean reservationCreated,
            boolean staleReservation,
            boolean failedReservation) {
        return new IdempotencyDecision(
                IdempotencyDecisionType.OWNER,
                record,
                ownerToken,
                null,
                lookupHit,
                reservationCreated,
                staleReservation,
                failedReservation);
    }

    public static IdempotencyDecision replay(IdempotencyRecord record) {
        return new IdempotencyDecision(
                IdempotencyDecisionType.REPLAY,
                record,
                null,
                null,
                true,
                false,
                false,
                false);
    }

    public static IdempotencyDecision conflict(IdempotencyRecord record, String conflictReason) {
        return new IdempotencyDecision(
                IdempotencyDecisionType.CONFLICT,
                record,
                null,
                conflictReason,
                true,
                false,
                false,
                false);
    }

    public static IdempotencyDecision waitForCompletion(IdempotencyRecord record) {
        return new IdempotencyDecision(
                IdempotencyDecisionType.WAIT,
                record,
                null,
                "IN_PROGRESS",
                true,
                false,
                false,
                false);
    }
}
