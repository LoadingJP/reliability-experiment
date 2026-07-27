package com.jhabindra.research.experimentrunner.core;

import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ExperimentRunnerTest {

    @Test
    void selectsLedgerEventOnlyFromSuccessfulPaymentObservations() {
        List<RequestObservation> failedOnly = List.of(
                observation(0, false, "evt-failed-0"),
                observation(1, false, "evt-failed-1"));

        assertNull(ExperimentRunner.firstSuccessfulEventId(failedOnly));

        List<RequestObservation> mixed = List.of(
                observation(0, false, "evt-failed"),
                observation(1, true, "evt-approved"));

        assertEquals("evt-approved", ExperimentRunner.firstSuccessfulEventId(mixed));
    }

    private RequestObservation observation(int requestIndex, boolean success, String eventId) {
        return new RequestObservation(
                "run",
                "fraud-slow-controlled",
                1,
                requestIndex,
                "request-" + requestIndex,
                null,
                eventId,
                Instant.now(),
                Instant.now(),
                10L,
                200,
                success,
                eventId == null ? null : eventId.replace("evt-", "pay-"),
                false,
                success ? null : "CIRCUIT_OPEN",
                success ? null : "CIRCUIT_OPEN",
                "SLOW",
                "CONTROLLED",
                "NONE",
                "IDEMPOTENT",
                "NORMAL",
                1,
                success ? 1 : 0,
                0,
                success ? "APPROVED" : "FAILED",
                success ? "PAYMENT_APPROVED" : "RESILIENCE_REJECTED",
                null,
                JsonSupport.mapper().createObjectNode());
    }
}
