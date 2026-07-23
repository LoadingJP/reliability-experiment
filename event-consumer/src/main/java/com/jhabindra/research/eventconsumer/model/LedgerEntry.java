package com.jhabindra.research.eventconsumer.model;

import com.jhabindra.research.eventcontract.PaymentCompletedEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "ledger_entries",
        indexes = {
                @Index(name = "idx_ledger_entries_event_id", columnList = "event_id"),
                @Index(name = "idx_ledger_entries_payment_id", columnList = "payment_id")
        })
public class LedgerEntry {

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

    @Column(name = "account_id", nullable = false, length = 128)
    private String accountId;

    @Column(name = "merchant_id", nullable = false, length = 128)
    private String merchantId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "idempotency_key", length = 256)
    private String idempotencyKey;

    @Column(name = "delivery_attempt", nullable = false)
    private int deliveryAttempt;

    @Column(name = "event_completed_at", nullable = false)
    private Instant eventCompletedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected LedgerEntry() {
    }

    public LedgerEntry(PaymentCompletedEvent event, int deliveryAttempt) {
        Instant now = Instant.now();
        this.eventId = event.eventId();
        this.eventVersion = event.eventVersion();
        this.paymentId = event.paymentId();
        this.requestId = event.requestId();
        this.runId = event.runId();
        this.accountId = event.accountId();
        this.merchantId = event.merchantId();
        this.amount = event.amount();
        this.currency = event.currency();
        this.idempotencyKey = event.idempotencyKey();
        this.deliveryAttempt = deliveryAttempt;
        this.eventCompletedAt = event.completedAt();
        this.createdAt = now;
        this.processedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public int getDeliveryAttempt() {
        return deliveryAttempt;
    }
}
