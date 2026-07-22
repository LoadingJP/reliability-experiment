package com.jhabindra.research.eventconsumer.model;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(
        name = "processed_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_processed_events_event_id",
                columnNames = "event_id"))
public class ProcessedEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 96)
    private String eventId;

    @Column(name = "event_version", nullable = false)
    private int eventVersion;

    @Column(name = "payment_id", nullable = false, length = 96)
    private String paymentId;

    @Column(name = "request_id", nullable = false, length = 128)
    private String requestId;

    @Column(name = "run_id", nullable = false, length = 128)
    private String runId;

    @Column(name = "reservation_created_at", nullable = false)
    private Instant reservationCreatedAt;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    @Column(name = "delivery_count", nullable = false)
    private int deliveryCount;

    protected ProcessedEvent() {
    }

    public ProcessedEvent(PaymentCompletedEvent event, Instant processedAt, int deliveryCount) {
        this.eventId = event.eventId();
        this.eventVersion = event.eventVersion();
        this.paymentId = event.paymentId();
        this.requestId = event.requestId();
        this.runId = event.runId();
        this.reservationCreatedAt = processedAt;
        this.processedAt = processedAt;
        this.deliveryCount = deliveryCount;
    }

    public String getEventId() {
        return eventId;
    }

    public String getPaymentId() {
        return paymentId;
    }
}
