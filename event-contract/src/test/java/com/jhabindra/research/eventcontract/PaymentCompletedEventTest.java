package com.jhabindra.research.eventcontract;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentCompletedEventTest {

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void serializesAndDeserializesWithSchemaVersion() throws JsonProcessingException {
        PaymentCompletedEvent event = new PaymentCompletedEvent(
                "evt-1",
                1,
                "pay-1",
                "req-1",
                "run-1",
                "acct-1",
                "merchant-1",
                new BigDecimal("25.50"),
                "USD",
                "idem-1",
                Instant.parse("2026-07-21T12:00:00Z"));

        String json = objectMapper.writeValueAsString(event);
        PaymentCompletedEvent roundTrip = objectMapper.readValue(json, PaymentCompletedEvent.class);

        assertThat(roundTrip.eventId()).isEqualTo("evt-1");
        assertThat(roundTrip.eventVersion()).isEqualTo(1);
        assertThat(roundTrip.paymentId()).isEqualTo("pay-1");
        assertThat(roundTrip.idempotencyKey()).isEqualTo("idem-1");
        assertThat(roundTrip.amount()).isEqualByComparingTo("25.50");
    }

    @Test
    void factoryUsesStableSchemaVersionAndNormalizesCurrency() {
        PaymentCompletedEvent event = PaymentCompletedEvent.from(
                "pay-1",
                "req-1",
                "run-1",
                "acct-1",
                "merchant-1",
                new BigDecimal("25.50"),
                "usd",
                "idem-1");

        assertThat(event.eventId()).isEqualTo("evt-pay-1");
        assertThat(event.eventVersion()).isEqualTo(PaymentCompletedEvent.SCHEMA_VERSION);
        assertThat(event.currency()).isEqualTo("USD");
        assertThat(event.idempotencyKey()).isEqualTo("idem-1");
    }

    @Test
    void schemaVersionRemainsOneForCurrentContract() {
        assertThat(PaymentCompletedEvent.SCHEMA_VERSION).isEqualTo(1);
    }
}
