package com.jhabindra.research.paymentservice.persistence;

import com.jhabindra.research.paymentservice.idempotency.IdempotencyMode;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "idempotency_records", uniqueConstraints = @UniqueConstraint(name = "uk_idempotency_key", columnNames = "idempotency_key"))
public class IdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private String idempotencyKey;

    @Column(name = "fingerprint", nullable = false)
    private String fingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false)
    private IdempotencyMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private IdempotencyStatus status;

    @Column(name = "owner_token")
    private String ownerToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "response_payment_id")
    private String responsePaymentId;

    @Column(name = "response_request_id")
    private String responseRequestId;

    @Column(name = "response_run_id")
    private String responseRunId;

    @Column(name = "response_payment_status")
    private String responsePaymentStatus;

    @Column(name = "response_fraud_decision")
    private String responseFraudDecision;

    @Column(name = "response_resilience_mode")
    private String responseResilienceMode;

    @Column(name = "response_ablation_cell")
    private String responseAblationCell;

    @Column(name = "response_final_outcome")
    private String responseFinalOutcome;

    @Column(name = "response_total_latency_ms")
    private Long responseTotalLatencyMs;

    @Column(name = "response_fraud_service_call_count")
    private Integer responseFraudServiceCallCount;

    @Column(name = "response_retry_count")
    private Integer responseRetryCount;

    @Column(name = "response_error_category")
    private String responseErrorCategory;

    @Column(name = "response_duplicate")
    private Boolean responseDuplicate;

    @Column(name = "response_idempotency_mode")
    private String responseIdempotencyMode;

    @Column(name = "response_idempotency_status")
    private String responseIdempotencyStatus;

    @Column(name = "response_original_payment_id")
    private String responseOriginalPaymentId;

    @Column(name = "response_conflict_reason")
    private String responseConflictReason;

    public IdempotencyRecord() {
    }

    public IdempotencyRecord(String idempotencyKey, String fingerprint, IdempotencyMode mode, IdempotencyStatus status, String ownerToken, Instant expiresAt) {
        this.idempotencyKey = idempotencyKey;
        this.fingerprint = fingerprint;
        this.mode = mode;
        this.status = status;
        this.ownerToken = ownerToken;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    public void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public IdempotencyMode getMode() {
        return mode;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public void setStatus(IdempotencyStatus status) {
        this.status = status;
    }

    public String getOwnerToken() {
        return ownerToken;
    }

    public void setOwnerToken(String ownerToken) {
        this.ownerToken = ownerToken;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public String getResponsePaymentId() {
        return responsePaymentId;
    }

    public void setResponsePaymentId(String responsePaymentId) {
        this.responsePaymentId = responsePaymentId;
    }

    public String getResponseRequestId() {
        return responseRequestId;
    }

    public void setResponseRequestId(String responseRequestId) {
        this.responseRequestId = responseRequestId;
    }

    public String getResponseRunId() {
        return responseRunId;
    }

    public void setResponseRunId(String responseRunId) {
        this.responseRunId = responseRunId;
    }

    public String getResponsePaymentStatus() {
        return responsePaymentStatus;
    }

    public void setResponsePaymentStatus(String responsePaymentStatus) {
        this.responsePaymentStatus = responsePaymentStatus;
    }

    public String getResponseFraudDecision() {
        return responseFraudDecision;
    }

    public void setResponseFraudDecision(String responseFraudDecision) {
        this.responseFraudDecision = responseFraudDecision;
    }

    public String getResponseResilienceMode() {
        return responseResilienceMode;
    }

    public void setResponseResilienceMode(String responseResilienceMode) {
        this.responseResilienceMode = responseResilienceMode;
    }

    public String getResponseAblationCell() {
        return responseAblationCell;
    }

    public void setResponseAblationCell(String responseAblationCell) {
        this.responseAblationCell = responseAblationCell;
    }

    public String getResponseFinalOutcome() {
        return responseFinalOutcome;
    }

    public void setResponseFinalOutcome(String responseFinalOutcome) {
        this.responseFinalOutcome = responseFinalOutcome;
    }

    public Long getResponseTotalLatencyMs() {
        return responseTotalLatencyMs;
    }

    public void setResponseTotalLatencyMs(Long responseTotalLatencyMs) {
        this.responseTotalLatencyMs = responseTotalLatencyMs;
    }

    public Integer getResponseFraudServiceCallCount() {
        return responseFraudServiceCallCount;
    }

    public void setResponseFraudServiceCallCount(Integer responseFraudServiceCallCount) {
        this.responseFraudServiceCallCount = responseFraudServiceCallCount;
    }

    public Integer getResponseRetryCount() {
        return responseRetryCount;
    }

    public void setResponseRetryCount(Integer responseRetryCount) {
        this.responseRetryCount = responseRetryCount;
    }

    public String getResponseErrorCategory() {
        return responseErrorCategory;
    }

    public void setResponseErrorCategory(String responseErrorCategory) {
        this.responseErrorCategory = responseErrorCategory;
    }

    public Boolean getResponseDuplicate() {
        return responseDuplicate;
    }

    public void setResponseDuplicate(Boolean responseDuplicate) {
        this.responseDuplicate = responseDuplicate;
    }

    public String getResponseIdempotencyMode() {
        return responseIdempotencyMode;
    }

    public void setResponseIdempotencyMode(String responseIdempotencyMode) {
        this.responseIdempotencyMode = responseIdempotencyMode;
    }

    public String getResponseIdempotencyStatus() {
        return responseIdempotencyStatus;
    }

    public void setResponseIdempotencyStatus(String responseIdempotencyStatus) {
        this.responseIdempotencyStatus = responseIdempotencyStatus;
    }

    public String getResponseOriginalPaymentId() {
        return responseOriginalPaymentId;
    }

    public void setResponseOriginalPaymentId(String responseOriginalPaymentId) {
        this.responseOriginalPaymentId = responseOriginalPaymentId;
    }

    public String getResponseConflictReason() {
        return responseConflictReason;
    }

    public void setResponseConflictReason(String responseConflictReason) {
        this.responseConflictReason = responseConflictReason;
    }

    public void clearStoredResponse() {
        this.responsePaymentId = null;
        this.responseRequestId = null;
        this.responseRunId = null;
        this.responsePaymentStatus = null;
        this.responseFraudDecision = null;
        this.responseResilienceMode = null;
        this.responseAblationCell = null;
        this.responseFinalOutcome = null;
        this.responseTotalLatencyMs = null;
        this.responseFraudServiceCallCount = null;
        this.responseRetryCount = null;
        this.responseErrorCategory = null;
        this.responseDuplicate = null;
        this.responseIdempotencyMode = null;
        this.responseIdempotencyStatus = null;
        this.responseOriginalPaymentId = null;
        this.responseConflictReason = null;
    }
}
