package com.jhabindra.research.eventconsumer.listener;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import com.jhabindra.research.eventconsumer.metrics.EventConsumerMetrics;
import com.jhabindra.research.eventconsumer.service.PaymentEventConsumerService;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    private final PaymentEventConsumerService service;
    private final EventConsumerMetrics metrics;

    public PaymentEventListener(PaymentEventConsumerService service, EventConsumerMetrics metrics) {
        this.service = service;
        this.metrics = metrics;
    }

    @KafkaListener(topics = "${event.consumer.topic:payment-events}", groupId = "${spring.kafka.consumer.group-id:event-consumer-group}")
    public void onMessage(
            ConsumerRecord<String, PaymentCompletedEvent> record,
            Acknowledgment acknowledgment,
            Consumer<?, ?> consumer) {
        try {
            metrics.observeKafkaRecord(record, consumer);
            service.process(record.value());
            acknowledgment.acknowledge();
        } catch (RuntimeException ex) {
            throw ex;
        }
    }
}
