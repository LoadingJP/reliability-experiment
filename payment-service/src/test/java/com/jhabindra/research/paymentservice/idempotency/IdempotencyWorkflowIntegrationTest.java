package com.jhabindra.research.paymentservice.idempotency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.paymentservice.fraud.FraudCheckResponse;
import com.jhabindra.research.paymentservice.fraud.FraudClient;
import com.jhabindra.research.paymentservice.fraud.FraudClientException;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.FraudDecision;
import com.jhabindra.research.paymentservice.model.PaymentRequest;
import com.jhabindra.research.paymentservice.model.PaymentStatus;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRecord;
import com.jhabindra.research.paymentservice.persistence.IdempotencyRepository;
import com.jhabindra.research.paymentservice.persistence.PaymentRepository;
import com.jhabindra.research.paymentservice.service.PaymentEventPublisher;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:idempotency-workflow;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "payment.idempotency.mode=NONE",
        "payment.idempotency.stale-after=30s",
        "payment.idempotency.in-progress-wait-timeout=10s",
        "payment.idempotency.in-progress-poll-interval=10ms",
        "logging.level.org.springframework=INFO",
        "logging.level.org.hibernate.SQL=INFO"
})
@AutoConfigureMockMvc
class IdempotencyWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private IdempotencyRepository idempotencyRepository;

    @Autowired
    private IdempotencyRuntimeConfig idempotencyRuntimeConfig;

    @Autowired
    private MeterRegistry meterRegistry;

    @MockBean
    private FraudClient fraudClient;

    @MockBean
    private PaymentEventPublisher paymentEventPublisher;

    @BeforeEach
    void reset() {
        org.mockito.Mockito.reset(fraudClient, paymentEventPublisher);
        paymentRepository.deleteAll();
        idempotencyRepository.deleteAll();
        idempotencyRuntimeConfig.setMode(IdempotencyMode.NONE);
    }

    @Test
    void missingIdempotencyKeyReturnsBadRequestInAtomicMode() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);
        stubApprovedFraud();

        MvcResult result = mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestId": "req-1",
                                  "runId": "run-1",
                                  "accountId": "acct-1",
                                  "merchantId": "m-1",
                                  "amount": 25.00,
                                  "currency": "USD"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).contains("idempotencyStatus");
    }

    @Test
    void noneModeCreatesIndependentPaymentsForDuplicateRequests() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.NONE);
        stubApprovedFraud();

        String body = """
                {
                  "requestId": "req-dup",
                  "runId": "run-1",
                  "accountId": "acct-1",
                  "merchantId": "m-1",
                  "amount": 25.00,
                  "currency": "USD"
                }
                """;

        MvcResult first = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode firstBody = objectMapper.readTree(first.getResponse().getContentAsString());
        JsonNode secondBody = objectMapper.readTree(second.getResponse().getContentAsString());
        assertThat(firstBody.path("paymentId").asText()).isNotEqualTo(secondBody.path("paymentId").asText());
        assertThat(paymentRepository.count()).isEqualTo(2);
        verify(paymentEventPublisher, times(2)).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void atomicModeReplaysSamePayloadAndRejectsDifferentPayload() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);
        stubApprovedFraud();

        String sameBody = """
                {
                  "requestId": "req-dup",
                  "runId": "run-1",
                  "accountId": "acct-1",
                  "merchantId": "m-1",
                  "amount": 25.00,
                  "currency": "USD"
                }
                """;

        MvcResult first = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-atomic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sameBody))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult replay = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-atomic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sameBody))
                .andExpect(status().isOk())
                .andReturn();

        String differentBody = """
                {
                  "requestId": "req-dup-2",
                  "runId": "run-1",
                  "accountId": "acct-1",
                  "merchantId": "m-1",
                  "amount": 30.00,
                  "currency": "USD"
                }
                """;

        MvcResult conflict = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-atomic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(differentBody))
                .andExpect(status().isConflict())
                .andReturn();

        JsonNode firstBody = objectMapper.readTree(first.getResponse().getContentAsString());
        JsonNode replayBody = objectMapper.readTree(replay.getResponse().getContentAsString());
        JsonNode conflictBody = objectMapper.readTree(conflict.getResponse().getContentAsString());
        assertThat(firstBody.path("duplicate").asBoolean()).isFalse();
        assertThat(replayBody.path("duplicate").asBoolean()).isTrue();
        assertThat(replayBody.path("paymentId").asText()).isEqualTo(firstBody.path("paymentId").asText());
        assertThat(conflictBody.path("conflictReason").asText()).isEqualTo("PAYLOAD_MISMATCH");
        assertThat(paymentRepository.count()).isEqualTo(1);
        verify(paymentEventPublisher, times(1)).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void atomicModePreventsConcurrentDuplicateExecution() throws Exception {
        AtomicInteger fraudCalls = new AtomicInteger();
        when(fraudClient.check(any(), anyBoolean(), any())).thenAnswer(invocation -> {
            fraudCalls.incrementAndGet();
            Thread.sleep(100);
            return new FraudCheckResponse(
                    "stub-request",
                    FraudDecision.APPROVE,
                    null,
                    false,
                    1L,
                    1L);
        });

        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);

        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger duplicateCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        Future<?>[] futures = new Future<?>[threads];
        for (int i = 0; i < threads; i++) {
            final int requestIndex = i;
            futures[i] = executor.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    MvcResult result = mockMvc.perform(post("/payments")
                                    .header("Idempotency-Key", "key-concurrent")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(requestBody("req-concurrent-" + requestIndex)))
                            .andReturn();
                    if (result.getResponse().getStatus() == 200) {
                        successCount.incrementAndGet();
                        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
                        if (body.path("duplicate").asBoolean()) {
                            duplicateCount.incrementAndGet();
                        }
                    } else if (result.getResponse().getStatus() == 409) {
                        conflictCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }

        ready.await();
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(threads);
        assertThat(duplicateCount.get()).isEqualTo(threads - 1);
        assertThat(conflictCount.get()).isZero();
        assertThat(fraudCalls.get()).isEqualTo(1);
        assertThat(paymentRepository.count()).isEqualTo(1);
        verify(paymentEventPublisher, times(1)).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void missingIdempotencyKeyReturnsBadRequestInNonAtomicMode() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.NON_ATOMIC);
        stubApprovedFraud();

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-missing-non-atomic")))
                .andExpect(status().isBadRequest());

        assertThat(paymentRepository.count()).isZero();
    }

    @Test
    void nonAtomicModeReplaysSequentialDuplicate() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.NON_ATOMIC);
        stubApprovedFraud();

        MvcResult first = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-non-atomic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-non-atomic-1")))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult replay = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-non-atomic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-non-atomic-2")))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode firstBody = objectMapper.readTree(first.getResponse().getContentAsString());
        JsonNode replayBody = objectMapper.readTree(replay.getResponse().getContentAsString());
        assertThat(replayBody.path("duplicate").asBoolean()).isTrue();
        assertThat(replayBody.path("paymentId").asText()).isEqualTo(firstBody.path("paymentId").asText());
        assertThat(paymentRepository.count()).isEqualTo(1);
        verify(paymentEventPublisher, times(1)).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void nonAtomicModeExposesConcurrentRace() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.NON_ATOMIC);
        when(fraudClient.check(any(), anyBoolean(), any())).thenAnswer(invocation -> {
            Thread.sleep(100);
            return approvedFraudResponse();
        });

        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        Future<?>[] futures = new Future<?>[threads];
        for (int i = 0; i < threads; i++) {
            final int requestIndex = i;
            futures[i] = executor.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    MvcResult result = mockMvc.perform(post("/payments")
                                    .header("Idempotency-Key", "key-non-atomic-race")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(requestBody("req-race-" + requestIndex)))
                            .andReturn();
                    if (result.getResponse().getStatus() == 200) {
                        successCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }

        ready.await();
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(threads);
        assertThat(paymentRepository.count()).isGreaterThan(1);
    }

    @Test
    void atomicModeFailureAfterReservationDoesNotPermanentlyBlockKey() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);
        AtomicInteger attempts = new AtomicInteger();
        when(fraudClient.check(any(), anyBoolean(), any())).thenAnswer(invocation -> {
            if (attempts.incrementAndGet() == 1) {
                throw new FraudClientException(ErrorCategory.CONNECTION_REFUSED, true, "injected failure");
            }
            return approvedFraudResponse();
        });

        MvcResult failed = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-failure-recovery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-failure-1")))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult recovered = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-failure-recovery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-failure-2")))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode failedBody = objectMapper.readTree(failed.getResponse().getContentAsString());
        JsonNode recoveredBody = objectMapper.readTree(recovered.getResponse().getContentAsString());
        assertThat(failedBody.path("idempotencyStatus").asText()).isEqualTo("FAILED");
        assertThat(recoveredBody.path("paymentStatus").asText()).isEqualTo("APPROVED");
        assertThat(recoveredBody.path("duplicate").asBoolean()).isFalse();
        assertThat(paymentRepository.count()).isEqualTo(2);
        verify(paymentEventPublisher, times(1)).publish(any(String.class), any(PaymentRequest.class));
    }

    @Test
    void atomicModeRecoversStaleInProgressReservation() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);
        stubApprovedFraud();
        PaymentRequest request = paymentRequest("req-stale");
        IdempotencyRecord stale = new IdempotencyRecord(
                "key-stale",
                IdempotencyFingerprint.fingerprint(request),
                IdempotencyMode.ATOMIC,
                IdempotencyStatus.IN_PROGRESS,
                "abandoned-owner",
                Instant.now().minusSeconds(1));
        idempotencyRepository.saveAndFlush(stale);

        MvcResult recovered = mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-stale")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-stale")))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(recovered.getResponse().getContentAsString());
        assertThat(body.path("paymentStatus").asText()).isEqualTo("APPROVED");
        assertThat(body.path("idempotencyStatus").asText()).isEqualTo("COMPLETED");
        assertThat(paymentRepository.count()).isEqualTo(1);
    }

    @Test
    void idempotencyMetricsAreRecorded() throws Exception {
        idempotencyRuntimeConfig.setMode(IdempotencyMode.ATOMIC);
        stubApprovedFraud();

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-metrics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-metrics")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/payments")
                        .header("Idempotency-Key", "key-metrics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("req-metrics-replay")))
                .andExpect(status().isOk());

        assertThat(counter("payment.idempotency.lookups.total")).isGreaterThanOrEqualTo(2.0);
        assertThat(counter("payment.idempotency.lookup.hits.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("payment.idempotency.reservations.new.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("payment.idempotency.responses.completed_replays.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("payment.idempotency.prevented.duplicate.executions.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(counter("payment.records.created.total")).isGreaterThanOrEqualTo(1.0);
        assertThat(meterRegistry.find("payment.idempotency.lookup.latency").timer()).isNotNull();
        assertThat(meterRegistry.find("payment.idempotency.reservation.latency").timer()).isNotNull();
        assertThat(meterRegistry.find("payment.idempotency.concurrent.wait.duration").timer()).isNotNull();
    }

    private void stubApprovedFraud() {
        when(fraudClient.check(any(), anyBoolean(), any())).thenAnswer(invocation -> approvedFraudResponse());
    }

    private FraudCheckResponse approvedFraudResponse() {
        return new FraudCheckResponse(
                "stub-request",
                FraudDecision.APPROVE,
                null,
                false,
                1L,
                1L);
    }

    private double counter(String name) {
        return meterRegistry.find(name).counter().count();
    }

    private PaymentRequest paymentRequest(String requestId) {
        return new PaymentRequest(
                requestId,
                "run-1",
                "acct-1",
                "m-1",
                new BigDecimal("25.00"),
                "USD");
    }

    private String requestBody(String requestId) {
        return """
                {
                  "requestId": "%s",
                  "runId": "run-1",
                  "accountId": "acct-1",
                  "merchantId": "m-1",
                  "amount": 25.00,
                  "currency": "USD"
                }
                """.formatted(requestId);
    }
}
