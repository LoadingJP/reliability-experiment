package com.jhabindra.research.eventconsumer.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class EventConsumerMetrics {

    private final Counter eventsReceived;
    private final Counter uniqueEvents;
    private final Counter redeliveries;
    private final Counter processingSuccess;
    private final Counter processingFailure;
    private final Counter ledgerEffectsCreated;
    private final Counter duplicateLedgerEffects;
    private final Counter preventedDuplicateEffects;
    private final Counter failureBeforeCommit;
    private final Timer processingLatency;
    private final AtomicLong currentLag = new AtomicLong();
    private final AtomicLong currentOffsets = new AtomicLong();
    private final AtomicLong backlogDrainDurationMs = new AtomicLong();
    private final AtomicLong backlogStartedAtMs = new AtomicLong();

    public EventConsumerMetrics(MeterRegistry registry) {
        this.eventsReceived = Counter.builder("event.consumer.events.received.total")
                .description("Kafka events received by the event consumer")
                .register(registry);
        this.uniqueEvents = Counter.builder("event.consumer.events.unique.total")
                .description("Distinct events observed by the consumer")
                .register(registry);
        this.redeliveries = Counter.builder("event.consumer.events.redeliveries.total")
                .description("Kafka redelivery observations")
                .register(registry);
        this.processingSuccess = Counter.builder("event.consumer.processing.success.total")
                .description("Successful event processing attempts")
                .register(registry);
        this.processingFailure = Counter.builder("event.consumer.processing.failure.total")
                .description("Failed event processing attempts")
                .register(registry);
        this.ledgerEffectsCreated = Counter.builder("event.consumer.ledger.effects.created.total")
                .description("Ledger effects created")
                .register(registry);
        this.duplicateLedgerEffects = Counter.builder("event.consumer.ledger.effects.duplicate.total")
                .description("Duplicate ledger effects created in non-idempotent mode")
                .register(registry);
        this.preventedDuplicateEffects = Counter.builder("event.consumer.ledger.effects.prevented.total")
                .description("Duplicate ledger effects prevented by deduplication")
                .register(registry);
        this.failureBeforeCommit = Counter.builder("event.consumer.failure.before.commit.total")
                .description("Injected failures before offset commit")
                .register(registry);
        this.processingLatency = Timer.builder("event.consumer.processing.latency")
                .description("Processing latency per event")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);

        Gauge.builder("event.consumer.lag", currentLag, AtomicLong::get)
                .description("Observed consumer lag")
                .register(registry);
        Gauge.builder("event.consumer.current.offset", currentOffsets, AtomicLong::get)
                .description("Observed consumer offset")
                .register(registry);
        Gauge.builder("event.consumer.backlog.drain.duration", backlogDrainDurationMs, AtomicLong::get)
                .description("Observed backlog-drain duration in milliseconds")
                .register(registry);
    }

    public void recordEventReceived() {
        eventsReceived.increment();
    }

    public void recordUniqueEvent() {
        uniqueEvents.increment();
    }

    public void recordRedelivery() {
        redeliveries.increment();
    }

    public void recordProcessingSuccess() {
        processingSuccess.increment();
    }

    public void recordProcessingFailure() {
        processingFailure.increment();
    }

    public void recordLedgerEffectCreated() {
        ledgerEffectsCreated.increment();
    }

    public void recordDuplicateLedgerEffect() {
        duplicateLedgerEffects.increment();
    }

    public void recordPreventedDuplicateEffect() {
        preventedDuplicateEffects.increment();
    }

    public void recordFailureBeforeCommit() {
        failureBeforeCommit.increment();
    }

    public void recordProcessingLatency(long elapsedMs) {
        processingLatency.record(Duration.ofMillis(elapsedMs));
    }

    public void updateLag(long lag) {
        currentLag.set(lag);
        updateBacklogDrain(lag);
    }

    public void updateCurrentOffset(long offset) {
        currentOffsets.set(offset);
    }

    public void updateBacklogDrainDuration(long durationMs) {
        backlogDrainDurationMs.set(durationMs);
    }

    public void observeKafkaRecord(ConsumerRecord<?, ?> record, Consumer<?, ?> consumer) {
        updateCurrentOffset(record.offset());
        TopicPartition partition = new TopicPartition(record.topic(), record.partition());
        Map<TopicPartition, Long> endOffsets = consumer.endOffsets(Set.of(partition));
        Long endOffset = endOffsets.get(partition);
        if (endOffset != null) {
            updateLag(Math.max(0, endOffset - record.offset() - 1));
        }
    }

    private void updateBacklogDrain(long lag) {
        long now = Instant.now().toEpochMilli();
        if (lag > 0) {
            backlogStartedAtMs.compareAndSet(0, now);
            return;
        }
        long startedAt = backlogStartedAtMs.getAndSet(0);
        if (startedAt > 0) {
            backlogDrainDurationMs.set(now - startedAt);
        }
    }
}
