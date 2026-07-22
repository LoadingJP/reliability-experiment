package com.jhabindra.research.eventconsumer;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.eventconsumer.config.EventConsumerProperties;
import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.FaultMode;
import com.jhabindra.research.eventconsumer.repository.LedgerRepository;
import com.jhabindra.research.eventconsumer.repository.ProcessedEventRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:kafka-redelivery-test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=event-consumer-redelivery-test",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.consumer.enable-auto-commit=false",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer",
        "spring.kafka.producer.properties.spring.json.add.type.headers=false",
        "event.consumer.topic=payment-events",
        "event.consumer.retry-backoff-ms=50",
        "event.consumer.fail-after-ledger-write-once=true"
})
@EmbeddedKafka(partitions = 1, topics = "payment-events")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class KafkaRedeliveryIntegrationTest {

    @Autowired
    private KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate;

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
        properties.setFaultMode(FaultMode.FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT);
        properties.setFailAfterLedgerWriteOnce(true);
        properties.setRetryBackoffMs(50);
    }

    @Test
    void kafkaRedeliveryCreatesDuplicateLedgerEffectInNonIdempotentMode() throws Exception {
        properties.setMode(ConsumerMode.NON_IDEMPOTENT);
        PaymentCompletedEvent event = event("evt-kafka-non-idempotent");

        kafkaTemplate.send("payment-events", event.eventId(), event).get(10, TimeUnit.SECONDS);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(ledgerRepository.countByEventId(event.eventId())).isEqualTo(2));
        assertThat(counter("event.consumer.failure.before.commit.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("event.consumer.ledger.effects.duplicate.total")).isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void kafkaRedeliveryDoesNotCreateDuplicateLedgerEffectInIdempotentMode() throws Exception {
        properties.setMode(ConsumerMode.IDEMPOTENT);
        PaymentCompletedEvent event = event("evt-kafka-idempotent");
        double preventedBefore = counter("event.consumer.ledger.effects.prevented.total");

        kafkaTemplate.send("payment-events", event.eventId(), event).get(10, TimeUnit.SECONDS);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(ledgerRepository.countByEventId(event.eventId())).isEqualTo(1);
            assertThat(processedEventRepository.existsByEventId(event.eventId())).isTrue();
            assertThat(counter("event.consumer.ledger.effects.prevented.total")).isGreaterThan(preventedBefore);
        });
    }

    private PaymentCompletedEvent event(String eventId) {
        return new PaymentCompletedEvent(
                eventId,
                1,
                "pay-" + eventId,
                "req-" + eventId,
                "run-kafka",
                "acct-1",
                "merchant-1",
                new BigDecimal("25.50"),
                "USD",
                "idem-" + eventId,
                Instant.parse("2026-07-21T12:00:00Z"));
    }

    private double counter(String name) {
        return meterRegistry.get(name).counter().count();
    }
}
