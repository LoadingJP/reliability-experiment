package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.paymentservice.fraud.FraudCheckRequest;
import com.jhabindra.research.paymentservice.fraud.FraudCheckResponse;
import com.jhabindra.research.paymentservice.fraud.FraudClient;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyMode;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyReservationService;
import com.jhabindra.research.paymentservice.idempotency.IdempotencyRuntimeConfig;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.FraudDecision;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import com.jhabindra.research.paymentservice.model.PaymentResponse;
import com.jhabindra.research.paymentservice.model.PaymentStatus;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRepository;
import com.jhabindra.research.paymentservice.persistence.PaymentRepository;
import com.jhabindra.research.paymentservice.resilience.PaymentRuntimeConfig;
import com.jhabindra.research.paymentservice.resilience.ResilienceComponents;
import com.jhabindra.research.paymentservice.resilience.ResiliencePlan;
import com.jhabindra.research.paymentservice.resilience.RetryFactory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentProcessingServiceTest {

    @Test
    void publishesPaymentEventAfterSuccessfulApproval() {
        FraudClient fraudClient = mock(FraudClient.class);
        PaymentRuntimeConfig runtimeConfig = mock(PaymentRuntimeConfig.class);
        ResilienceComponents resilienceComponents = mock(ResilienceComponents.class);
        RetryFactory retryFactory = mock(RetryFactory.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        IdempotencyRepository idempotencyRepository = mock(IdempotencyRepository.class);
        IdempotencyReservationService reservationService = mock(IdempotencyReservationService.class);
        IdempotencyRuntimeConfig idempotencyRuntimeConfig = mock(IdempotencyRuntimeConfig.class);

        when(runtimeConfig.currentPlan()).thenReturn(ResiliencePlan.forSelection(ResilienceMode.BASELINE, AblationCell.NONE));
        when(idempotencyRuntimeConfig.currentMode()).thenReturn(IdempotencyMode.NONE);
        when(fraudClient.check(any(FraudCheckRequest.class), any(Boolean.class), any())).thenReturn(
                new FraudCheckResponse("req-1", FraudDecision.APPROVE, "NORMAL", false, 1, 1));

        PaymentProcessingService service = new PaymentProcessingService(
                fraudClient,
                runtimeConfig,
                resilienceComponents,
                retryFactory,
                metrics,
                paymentRepository,
                idempotencyRepository,
                reservationService,
                idempotencyRuntimeConfig,
                publisher);

        PaymentRequest request = new PaymentRequest(
                "req-1",
                "run-1",
                "account-1",
                "merchant-1",
                new BigDecimal("15.00"),
                "usd",
                "idem-1");

        PaymentResponse response = service.process(request, request.idempotencyKey()).getBody();

        assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        ArgumentCaptor<String> paymentIdCaptor = ArgumentCaptor.forClass(String.class);
        verify(publisher).publish(paymentIdCaptor.capture(), any(PaymentRequest.class));
        assertThat(paymentIdCaptor.getValue()).startsWith("pay-");
    }

    @Test
    void doesNotPublishForFailedPayments() {
        FraudClient fraudClient = mock(FraudClient.class);
        PaymentRuntimeConfig runtimeConfig = mock(PaymentRuntimeConfig.class);
        ResilienceComponents resilienceComponents = mock(ResilienceComponents.class);
        RetryFactory retryFactory = mock(RetryFactory.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        IdempotencyRepository idempotencyRepository = mock(IdempotencyRepository.class);
        IdempotencyReservationService reservationService = mock(IdempotencyReservationService.class);
        IdempotencyRuntimeConfig idempotencyRuntimeConfig = mock(IdempotencyRuntimeConfig.class);

        when(runtimeConfig.currentPlan()).thenReturn(ResiliencePlan.forSelection(ResilienceMode.BASELINE, AblationCell.NONE));
        when(idempotencyRuntimeConfig.currentMode()).thenReturn(IdempotencyMode.NONE);
        when(fraudClient.check(any(FraudCheckRequest.class), any(Boolean.class), any())).thenReturn(
                new FraudCheckResponse("req-1", FraudDecision.REJECT, "NORMAL", false, 1, 1));

        PaymentProcessingService service = new PaymentProcessingService(
                fraudClient,
                runtimeConfig,
                resilienceComponents,
                retryFactory,
                metrics,
                paymentRepository,
                idempotencyRepository,
                reservationService,
                idempotencyRuntimeConfig,
                publisher);

        PaymentRequest request = new PaymentRequest(
                "req-1",
                "run-1",
                "account-1",
                "merchant-1",
                new BigDecimal("15.00"),
                "usd",
                "idem-1");

        PaymentResponse response = service.process(request, request.idempotencyKey()).getBody();

        assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.REJECTED);
        verify(publisher, never()).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void doesNotPublishForDownstreamFailure() {
        FraudClient fraudClient = mock(FraudClient.class);
        PaymentRuntimeConfig runtimeConfig = mock(PaymentRuntimeConfig.class);
        ResilienceComponents resilienceComponents = mock(ResilienceComponents.class);
        RetryFactory retryFactory = mock(RetryFactory.class);
        PaymentMetrics metrics = mock(PaymentMetrics.class);
        PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        IdempotencyRepository idempotencyRepository = mock(IdempotencyRepository.class);
        IdempotencyReservationService reservationService = mock(IdempotencyReservationService.class);
        IdempotencyRuntimeConfig idempotencyRuntimeConfig = mock(IdempotencyRuntimeConfig.class);

        when(runtimeConfig.currentPlan()).thenReturn(ResiliencePlan.forSelection(ResilienceMode.BASELINE, AblationCell.NONE));
        when(idempotencyRuntimeConfig.currentMode()).thenReturn(IdempotencyMode.NONE);
        when(fraudClient.check(any(FraudCheckRequest.class), any(Boolean.class), any())).thenThrow(
                new com.jhabindra.research.paymentservice.fraud.FraudClientException(
                        ErrorCategory.RESPONSE_TIMEOUT,
                        true,
                        "timeout"));

        PaymentProcessingService service = new PaymentProcessingService(
                fraudClient,
                runtimeConfig,
                resilienceComponents,
                retryFactory,
                metrics,
                paymentRepository,
                idempotencyRepository,
                reservationService,
                idempotencyRuntimeConfig,
                publisher);

        PaymentRequest request = new PaymentRequest(
                "req-1",
                "run-1",
                "account-1",
                "merchant-1",
                new BigDecimal("15.00"),
                "usd",
                "idem-1");

        PaymentResponse response = service.process(request, request.idempotencyKey()).getBody();

        assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(publisher, never()).publish(any(String.class), any(PaymentRequest.class));
    }
}
