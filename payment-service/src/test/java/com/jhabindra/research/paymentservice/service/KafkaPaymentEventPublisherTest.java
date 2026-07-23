package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaPaymentEventPublisherTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void publishesPaymentCompletedContractToConfiguredTopic() {
        KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate = mock(KafkaTemplate.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        SendResult<String, PaymentCompletedEvent> sendResult = mock(SendResult.class);
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));
        KafkaPaymentEventPublisher publisher = new KafkaPaymentEventPublisher(kafkaTemplate, metrics, "payment-events");

        publisher.publish("pay-1", request());

        ArgumentCaptor<ProducerRecord<String, PaymentCompletedEvent>> captor =
                ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());
        ProducerRecord<String, PaymentCompletedEvent> record = captor.getValue();
        assertThat(record.topic()).isEqualTo("payment-events");
        assertThat(record.key()).isEqualTo("req-1");
        assertThat(record.value().eventId()).isEqualTo("evt-pay-1");
        assertThat(record.value().eventVersion()).isEqualTo(PaymentCompletedEvent.SCHEMA_VERSION);
        assertThat(record.value().paymentId()).isEqualTo("pay-1");
        assertThat(record.value().idempotencyKey()).isEqualTo("idem-1");
        verify(metrics).recordEventPublicationSuccess();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void recordsAsynchronousPublicationFailure() {
        KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate = mock(KafkaTemplate.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        CompletableFuture<SendResult<String, PaymentCompletedEvent>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new TimeoutException("metadata unavailable"));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failed);
        KafkaPaymentEventPublisher publisher = new KafkaPaymentEventPublisher(kafkaTemplate, metrics, "payment-events");

        publisher.publish("pay-1", request());

        verify(metrics).recordEventPublicationFailure();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void recordsSynchronousPublicationFailureWithoutThrowingToPaymentFlow() {
        KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate = mock(KafkaTemplate.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenThrow(new IllegalStateException("producer closed"));
        KafkaPaymentEventPublisher publisher = new KafkaPaymentEventPublisher(kafkaTemplate, metrics, "payment-events");

        assertThatCode(() -> publisher.publish("pay-1", request())).doesNotThrowAnyException();

        verify(metrics).recordEventPublicationFailure();
    }

    private PaymentRequest request() {
        return new PaymentRequest(
                "req-1",
                "run-1",
                "account-1",
                "merchant-1",
                new BigDecimal("15.00"),
                "usd",
                "idem-1");
    }
}
