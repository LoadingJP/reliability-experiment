package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.paymentservice.fraud.FraudCheckRequest;
import com.jhabindra.research.paymentservice.fraud.FraudCheckResponse;
import com.jhabindra.research.paymentservice.fraud.FraudClient;
import com.jhabindra.research.paymentservice.fraud.FraudClientException;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.FinalOutcome;
import com.jhabindra.research.paymentservice.model.FraudDecision;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import com.jhabindra.research.paymentservice.model.PaymentResponse;
import com.jhabindra.research.paymentservice.model.PaymentStatus;
import com.jhabindra.research.paymentservice.model.RetryStrategy;
import com.jhabindra.research.paymentservice.resilience.PaymentRuntimeConfig;
import com.jhabindra.research.paymentservice.resilience.ResilienceComponents;
import com.jhabindra.research.paymentservice.resilience.ResiliencePlan;
import com.jhabindra.research.paymentservice.resilience.RetryFactory;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Service
public class PaymentProcessingService {

    private final FraudClient fraudClient;
    private final PaymentRuntimeConfig runtimeConfig;
    private final ResilienceComponents resilienceComponents;
    private final RetryFactory retryFactory;
    private final PaymentMetrics metrics;
    private final PaymentEventPublisher paymentEventPublisher;

    public PaymentProcessingService(
            FraudClient fraudClient,
            PaymentRuntimeConfig runtimeConfig,
            ResilienceComponents resilienceComponents,
            RetryFactory retryFactory,
            PaymentMetrics metrics,
            PaymentEventPublisher paymentEventPublisher) {
        this.fraudClient = fraudClient;
        this.runtimeConfig = runtimeConfig;
        this.resilienceComponents = resilienceComponents;
        this.retryFactory = retryFactory;
        this.metrics = metrics;
        this.paymentEventPublisher = paymentEventPublisher;
    }

    public PaymentResponse process(PaymentRequest request) {
        String paymentId = "pay-" + UUID.randomUUID();
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        ResiliencePlan plan = runtimeConfig.currentPlan();
        AtomicInteger fraudCallCount = new AtomicInteger();
        long startNanos = System.nanoTime();
        metrics.requestReceived(plan.mode());

        try {
            Supplier<FraudCheckResponse> supplier = () -> fraudClient.check(
                    new FraudCheckRequest(
                            paymentId,
                            request.accountId(),
                            request.amount(),
                            currency,
                            request.merchantId(),
                            request.requestId(),
                            request.runId()),
                    plan.timeoutEnabled(),
                    fraudCallCount);

            if (plan.bulkheadEnabled()) {
                Bulkhead bulkhead = resilienceComponents.bulkhead();
                supplier = Bulkhead.decorateSupplier(bulkhead, supplier);
            }
            if (plan.circuitBreakerEnabled()) {
                CircuitBreaker circuitBreaker = resilienceComponents.circuitBreaker();
                supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
            }
            if (plan.retryStrategy() != RetryStrategy.NONE) {
                Retry retry = retryFactory.create(plan.retryStrategy());
                supplier = Retry.decorateSupplier(retry, supplier);
            }

            FraudCheckResponse fraud = supplier.get();
            long elapsedMs = elapsedMs(startNanos);
            int fraudCalls = fraudCallCount.get();
            int retries = Math.max(0, fraudCalls - 1);
            if (fraud.fraudDecision() == FraudDecision.REJECT) {
                metrics.fraudRejected();
                metrics.requestFinished(elapsedMs, fraudCalls, retries);
                return response(paymentId, request, PaymentStatus.REJECTED, FraudDecision.REJECT,
                        FinalOutcome.FRAUD_REJECTED, elapsedMs, fraudCalls, retries, ErrorCategory.NONE, plan);
            }
            metrics.success();
            metrics.requestFinished(elapsedMs, fraudCalls, retries);
            paymentEventPublisher.publish(paymentId, request);
            return response(paymentId, request, PaymentStatus.APPROVED, FraudDecision.APPROVE,
                    FinalOutcome.PAYMENT_APPROVED, elapsedMs, fraudCalls, retries, ErrorCategory.NONE, plan);
        } catch (CallNotPermittedException e) {
            return failure(paymentId, request, startNanos, fraudCallCount, ErrorCategory.CIRCUIT_OPEN, plan);
        } catch (BulkheadFullException e) {
            return failure(paymentId, request, startNanos, fraudCallCount, ErrorCategory.BULKHEAD_REJECTED, plan);
        } catch (FraudClientException e) {
            return failure(paymentId, request, startNanos, fraudCallCount, e.category(), plan);
        } catch (RuntimeException e) {
            return failure(paymentId, request, startNanos, fraudCallCount,
                    ErrorCategory.UNEXPECTED_INTERNAL_FAILURE, plan);
        }
    }

    private PaymentResponse failure(
            String paymentId,
            PaymentRequest request,
            long startNanos,
            AtomicInteger fraudCallCount,
            ErrorCategory category,
            ResiliencePlan plan) {
        long elapsedMs = elapsedMs(startNanos);
        int fraudCalls = fraudCallCount.get();
        int retries = Math.max(0, fraudCalls - 1);
        metrics.error(category);
        metrics.requestFinished(elapsedMs, fraudCalls, retries);
        FinalOutcome outcome = (category == ErrorCategory.CIRCUIT_OPEN || category == ErrorCategory.BULKHEAD_REJECTED)
                ? FinalOutcome.RESILIENCE_REJECTED
                : FinalOutcome.DOWNSTREAM_FAILURE;
        return response(paymentId, request, PaymentStatus.FAILED, FraudDecision.UNKNOWN,
                outcome, elapsedMs, fraudCalls, retries, category, plan);
    }

    private PaymentResponse response(
            String paymentId,
            PaymentRequest request,
            PaymentStatus status,
            FraudDecision fraudDecision,
            FinalOutcome finalOutcome,
            long elapsedMs,
            int fraudCalls,
            int retries,
            ErrorCategory errorCategory,
            ResiliencePlan plan) {
        return new PaymentResponse(
                paymentId,
                request.requestId(),
                request.runId(),
                status,
                fraudDecision,
                plan.mode(),
                plan.ablationCell(),
                finalOutcome,
                elapsedMs,
                fraudCalls,
                retries,
                errorCategory);
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
