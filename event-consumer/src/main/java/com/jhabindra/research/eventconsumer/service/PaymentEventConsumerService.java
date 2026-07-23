package com.jhabindra.research.eventconsumer.service;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.eventconsumer.config.EventConsumerProperties;
import com.jhabindra.research.eventconsumer.metrics.EventConsumerMetrics;
import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.FaultMode;
import com.jhabindra.research.eventconsumer.repository.LedgerRepository;
import com.jhabindra.research.eventconsumer.repository.ProcessedEventRepository;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class PaymentEventConsumerService {

    private final LedgerRepository ledgerRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final EventPersistenceService persistenceService;
    private final EventConsumerProperties properties;
    private final EventConsumerMetrics metrics;
    private final ConcurrentMap<String, AtomicInteger> deliveryAttempts = new ConcurrentHashMap<>();
    private final Set<String> failedAfterLedgerWriteEvents = ConcurrentHashMap.newKeySet();

    public PaymentEventConsumerService(
            LedgerRepository ledgerRepository,
            ProcessedEventRepository processedEventRepository,
            EventPersistenceService persistenceService,
            EventConsumerProperties properties,
            EventConsumerMetrics metrics) {
        this.ledgerRepository = ledgerRepository;
        this.processedEventRepository = processedEventRepository;
        this.persistenceService = persistenceService;
        this.properties = properties;
        this.metrics = metrics;
    }

    public void process(PaymentCompletedEvent event) {
        metrics.recordEventReceived();
        validateEventVersion(event);

        boolean previouslyObserved = processedEventRepository.existsByEventId(event.eventId())
                || ledgerRepository.existsByEventId(event.eventId());
        int attempt = deliveryAttempts.computeIfAbsent(event.eventId(), ignored -> new AtomicInteger()).incrementAndGet();
        if (attempt > 1 || previouslyObserved) {
            metrics.recordRedelivery();
        }
        if (attempt == 1 && !previouslyObserved) {
            metrics.recordUniqueEvent();
        }

        if (properties.getFaultMode() == FaultMode.FAIL_BEFORE_PROCESSING) {
            metrics.recordProcessingFailure();
            throw new IllegalStateException("Injected failure before processing");
        }

        if (properties.getFaultMode() == FaultMode.PROCESSING_DELAY) {
            sleep(properties.getProcessingDelayMs());
        }

        if (properties.getFaultMode() == FaultMode.INTERMITTENT_FAILURE
                && attempt % (properties.getIntermittentFailureRate() > 0 ? properties.getIntermittentFailureRate() : 2) == 1) {
            metrics.recordProcessingFailure();
            throw new IllegalStateException("Injected intermittent failure");
        }

        long startNanos = System.nanoTime();
        long ledgerEffectsBefore = ledgerRepository.countByEventId(event.eventId());
        EventPersistenceService.PersistResult result = persistenceService.persist(event, properties.getMode(), attempt);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        metrics.recordProcessingLatency(elapsedMs);

        if (result.duplicate()) {
            metrics.recordPreventedDuplicateEffect();
            metrics.recordProcessingSuccess();
            return;
        }

        metrics.recordLedgerEffectCreated();
        if (properties.getMode() == ConsumerMode.NON_IDEMPOTENT && ledgerEffectsBefore > 0) {
            metrics.recordDuplicateLedgerEffect();
        }

        if (shouldFailAfterLedgerWrite(event)) {
            metrics.recordFailureBeforeCommit();
            metrics.recordProcessingFailure();
            throw new IllegalStateException("Injected failure after ledger write before offset commit");
        }

        metrics.recordProcessingSuccess();
    }

    private void validateEventVersion(PaymentCompletedEvent event) {
        if (event.eventVersion() != PaymentCompletedEvent.SCHEMA_VERSION) {
            metrics.recordProcessingFailure();
            throw new IllegalArgumentException("Unsupported payment event version: " + event.eventVersion());
        }
    }

    private boolean shouldFailAfterLedgerWrite(PaymentCompletedEvent event) {
        if (properties.getFaultMode() != FaultMode.FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT) {
            return false;
        }
        if (!properties.isFailAfterLedgerWriteOnce()) {
            return true;
        }
        return failedAfterLedgerWriteEvents.add(event.eventId());
    }

    private void sleep(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during processing delay", ex);
        }
    }
}
