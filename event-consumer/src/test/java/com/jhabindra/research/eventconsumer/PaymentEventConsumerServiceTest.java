package com.jhabindra.research.eventconsumer;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.eventconsumer.config.EventConsumerProperties;
import com.jhabindra.research.eventconsumer.metrics.EventConsumerMetrics;
import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.FaultMode;
import com.jhabindra.research.eventconsumer.repository.LedgerRepository;
import com.jhabindra.research.eventconsumer.repository.ProcessedEventRepository;
import com.jhabindra.research.eventconsumer.service.EventPersistenceService;
import com.jhabindra.research.eventconsumer.service.PaymentEventConsumerService;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class PaymentEventConsumerServiceTest {

    @Autowired
    private PaymentEventConsumerService service;

    @Autowired
    private EventPersistenceService persistenceService;

    @Autowired
    private LedgerRepository ledgerRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private EventConsumerProperties properties;

    @Autowired
    private MeterRegistry meterRegistry;

    @BeforeEach
    void reset() {
        ledgerRepository.deleteAll();
        processedEventRepository.deleteAll();
        properties.setMode(ConsumerMode.NON_IDEMPOTENT);
        properties.setFaultMode(FaultMode.NORMAL);
        properties.setProcessingDelayMs(0);
        properties.setIntermittentFailureRate(0);
        properties.setFailAfterLedgerWriteOnce(true);
    }

    @Test
    void nonIdempotentModeCreatesDuplicateLedgerEffectsOnRedelivery() {
        PaymentCompletedEvent event = event("evt-1");

        service.process(event);
        service.process(event);

        assertThat(ledgerRepository.count()).isEqualTo(2);
        assertThat(processedEventRepository.count()).isZero();
    }

    @Test
    void idempotentModePreventsDuplicateLedgerEffects() {
        properties.setMode(ConsumerMode.IDEMPOTENT);
        PaymentCompletedEvent event = event("evt-2");

        service.process(event);
        service.process(event);

        assertThat(ledgerRepository.count()).isEqualTo(1);
        assertThat(processedEventRepository.count()).isEqualTo(1);
    }

    @Test
    void failAfterLedgerWriteBeforeOffsetCommitThrowsAndLeavesLedgerPersisted() {
        properties.setFaultMode(FaultMode.FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT);
        PaymentCompletedEvent event = event("evt-3");

        assertThatThrownBy(() -> service.process(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Injected failure after ledger write");

        assertThat(ledgerRepository.count()).isEqualTo(1);
    }

    @Test
    void failBeforeProcessingDoesNotWriteLedgerOrProcessedEvent() {
        properties.setFaultMode(FaultMode.FAIL_BEFORE_PROCESSING);
        PaymentCompletedEvent event = event("evt-4");

        assertThatThrownBy(() -> service.process(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Injected failure before processing");

        assertThat(ledgerRepository.count()).isZero();
        assertThat(processedEventRepository.count()).isZero();
    }

    @Test
    void intermittentFailureFailsFirstAttemptThenProcessesRedelivery() {
        properties.setFaultMode(FaultMode.INTERMITTENT_FAILURE);
        properties.setIntermittentFailureRate(2);
        PaymentCompletedEvent event = event("evt-5");

        assertThatThrownBy(() -> service.process(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Injected intermittent failure");

        service.process(event);

        assertThat(ledgerRepository.count()).isEqualTo(1);
    }

    @Test
    void unsupportedEventVersionIsRejectedBeforeLedgerWrite() {
        PaymentCompletedEvent event = new PaymentCompletedEvent(
                "evt-unsupported",
                99,
                "pay-unsupported",
                "req-unsupported",
                "run-1",
                "acct-1",
                "merchant-1",
                new BigDecimal("25.50"),
                "USD",
                null,
                Instant.parse("2026-07-21T12:00:00Z"));

        assertThatThrownBy(() -> service.process(event))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported payment event version");

        assertThat(ledgerRepository.count()).isZero();
    }

    @Test
    void processedReservationRollsBackWhenLedgerWriteFails() {
        PaymentCompletedEvent invalidLedgerEvent = new PaymentCompletedEvent(
                "evt-invalid-ledger",
                1,
                "pay-invalid-ledger",
                "req-invalid-ledger",
                "run-1",
                null,
                "merchant-1",
                new BigDecimal("25.50"),
                "USD",
                null,
                Instant.parse("2026-07-21T12:00:00Z"));

        assertThatThrownBy(() -> persistenceService.persist(invalidLedgerEvent, ConsumerMode.IDEMPOTENT, 1))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(processedEventRepository.existsByEventId("evt-invalid-ledger")).isFalse();
        assertThat(ledgerRepository.countByEventId("evt-invalid-ledger")).isZero();
    }

    @Test
    void metricsRecordDuplicateLedgerAndPreventedDuplicateEffects() {
        PaymentCompletedEvent unsafeEvent = event("evt-metrics-unsafe");
        service.process(unsafeEvent);
        service.process(unsafeEvent);

        properties.setMode(ConsumerMode.IDEMPOTENT);
        PaymentCompletedEvent safeEvent = event("evt-metrics-safe");
        service.process(safeEvent);
        service.process(safeEvent);

        assertThat(counter("event.consumer.ledger.effects.duplicate.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("event.consumer.ledger.effects.prevented.total")).isGreaterThanOrEqualTo(1.0);
    }

    private PaymentCompletedEvent event(String eventId) {
        return new PaymentCompletedEvent(
                eventId,
                1,
                "pay-" + eventId,
                "req-" + eventId,
                "run-1",
                "acct-1",
                "merchant-1",
                new BigDecimal("25.50"),
                "USD",
                "idem-1",
                Instant.parse("2026-07-21T12:00:00Z"));
    }

    private double counter(String name) {
        return meterRegistry.get(name).counter().count();
    }
}
