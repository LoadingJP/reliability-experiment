package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaPaymentEventPublisher implements PaymentEventPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(KafkaPaymentEventPublisher.class);

    private final KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate;
    private final PaymentMetrics metrics;
    private final String topic;
    private final boolean enabled;

    @Autowired
    public KafkaPaymentEventPublisher(
            KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate,
            PaymentMetrics metrics,
            @Value("${payment.events.topic:payment-events}") String topic,
            @Value("${payment.events.enabled:true}") boolean enabled) {
        this.kafkaTemplate = kafkaTemplate;
        this.metrics = metrics;
        this.topic = topic;
        this.enabled = enabled;
    }

    public KafkaPaymentEventPublisher(
            KafkaTemplate<String, PaymentCompletedEvent> kafkaTemplate,
            PaymentMetrics metrics,
            String topic) {
        this(kafkaTemplate, metrics, topic, true);
    }

    @Override
    public void publish(String paymentId, PaymentRequest request) {
        if (!enabled) {
            return;
        }
        PaymentCompletedEvent event = PaymentCompletedEvent.from(
                paymentId,
                request.requestId(),
                request.runId(),
                request.accountId(),
                request.merchantId(),
                request.amount(),
                request.currency(),
                request.idempotencyKey());
        try {
            kafkaTemplate.send(new ProducerRecord<>(topic, request.requestId(), event))
                    .whenComplete((result, throwable) -> {
                        if (throwable != null) {
                            metrics.recordEventPublicationFailure();
                            LOGGER.warn("Payment event publication failed for eventId={}", event.eventId(), throwable);
                        } else {
                            metrics.recordEventPublicationSuccess();
                        }
                    });
        } catch (RuntimeException ex) {
            metrics.recordEventPublicationFailure();
            LOGGER.warn("Payment event publication failed before send for eventId={}", event.eventId(), ex);
        }
    }
}
