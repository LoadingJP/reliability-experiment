package com.jhabindra.research.eventconsumer.service;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.LedgerEntry;
import com.jhabindra.research.eventconsumer.model.ProcessedEvent;
import com.jhabindra.research.eventconsumer.repository.LedgerRepository;
import com.jhabindra.research.eventconsumer.repository.ProcessedEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

@Service
public class EventPersistenceService {

    private final LedgerRepository ledgerRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final TransactionTemplate transactionTemplate;

    public EventPersistenceService(
            LedgerRepository ledgerRepository,
            ProcessedEventRepository processedEventRepository,
            TransactionTemplate transactionTemplate) {
        this.ledgerRepository = ledgerRepository;
        this.processedEventRepository = processedEventRepository;
        this.transactionTemplate = transactionTemplate;
    }

    public PersistResult persist(PaymentCompletedEvent event, ConsumerMode mode, int deliveryAttempt) {
        if (mode == ConsumerMode.NON_IDEMPOTENT) {
            return persistNonIdempotently(event, deliveryAttempt);
        }
        return persistIdempotently(event, deliveryAttempt);
    }

    private PersistResult persistNonIdempotently(PaymentCompletedEvent event, int deliveryAttempt) {
        return transactionTemplate.execute(status -> {
            ledgerRepository.saveAndFlush(new LedgerEntry(event, deliveryAttempt));
            return PersistResult.created();
        });
    }

    private PersistResult persistIdempotently(PaymentCompletedEvent event, int deliveryAttempt) {
        try {
            return transactionTemplate.execute(status -> {
                Instant now = Instant.now();
                processedEventRepository.saveAndFlush(new ProcessedEvent(event, now, deliveryAttempt));
                ledgerRepository.saveAndFlush(new LedgerEntry(event, deliveryAttempt));
                return PersistResult.created();
            });
        } catch (DataIntegrityViolationException duplicateOrPersistenceFailure) {
            if (processedEventRepository.existsByEventId(event.eventId())) {
                return PersistResult.duplicated();
            }
            throw duplicateOrPersistenceFailure;
        }
    }

    public record PersistResult(boolean duplicate) {
        public static PersistResult created() {
            return new PersistResult(false);
        }

        public static PersistResult duplicated() {
            return new PersistResult(true);
        }
    }
}
