package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.client.PaymentClient;
import com.jhabindra.research.experimentrunner.client.ServiceClientException;
import com.jhabindra.research.experimentrunner.config.PayloadSettings;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.model.PaymentRequestBody;
import com.jhabindra.research.experimentrunner.model.PaymentResponseBody;
import com.jhabindra.research.experimentrunner.model.RequestObservation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class WorkloadExecutor {

    private final PaymentClient paymentClient;
    private final PayloadSettings payload;

    public WorkloadExecutor(PaymentClient paymentClient, PayloadSettings payload) {
        this.paymentClient = paymentClient;
        this.payload = payload;
    }

    public List<RequestObservation> execute(String runId, ScenarioDefinition scenario, int iteration, int requestCount)
            throws InterruptedException {
        int concurrency = Math.max(1, Math.min(scenario.getConcurrency(), requestCount));
        if (concurrency == 1) {
            List<RequestObservation> observations = new ArrayList<>();
            for (int index = 0; index < requestCount; index++) {
                observations.add(callPayment(runId, scenario, iteration, index));
            }
            return observations;
        }

        ExecutorService executor = Executors.newFixedThreadPool(concurrency, new RunnerThreadFactory(scenario.getScenarioId()));
        CountDownLatch startGate = new CountDownLatch(1);
        boolean interrupted = false;
        try {
            List<Future<RequestObservation>> futures = new ArrayList<>();
            for (int index = 0; index < requestCount; index++) {
                int requestIndex = index;
                futures.add(executor.submit(waitingTask(startGate, runId, scenario, iteration, requestIndex)));
            }
            startGate.countDown();
            List<RequestObservation> observations = new ArrayList<>();
            for (Future<RequestObservation> future : futures) {
                try {
                    observations.add(future.get());
                } catch (ExecutionException ex) {
                    observations.add(unexpectedFailure(runId, scenario, iteration, observations.size(), ex.getCause()));
                }
            }
            observations.sort(Comparator.comparingInt(RequestObservation::requestIndex));
            return observations;
        } catch (InterruptedException ex) {
            interrupted = true;
            futuresCancel(executor);
            Thread.currentThread().interrupt();
            throw ex;
        } finally {
            if (!interrupted) {
                shutdown(executor);
            }
        }
    }

    public void runWarmup(String runId, ScenarioDefinition scenario) throws InterruptedException {
        if (scenario.getWarmupCount() > 0) {
            execute(runId, scenario, 0, scenario.getWarmupCount());
        }
    }

    public static void shutdown(ExecutorService executor) throws InterruptedException {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Executor did not terminate cleanly");
                }
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
            throw ex;
        }
    }

    private Callable<RequestObservation> waitingTask(
            CountDownLatch startGate,
            String runId,
            ScenarioDefinition scenario,
            int iteration,
            int requestIndex) {
        return () -> {
            startGate.await();
            return callPayment(runId, scenario, iteration, requestIndex);
        };
    }

    private RequestObservation callPayment(String runId, ScenarioDefinition scenario, int iteration, int requestIndex) {
        String requestId = ExperimentIds.requestId(runId, scenario, iteration, requestIndex);
        String idempotencyKey = ExperimentIds.idempotencyKey(runId, scenario, iteration, requestIndex);
        PaymentRequestBody body = requestBody(runId, scenario, requestId, idempotencyKey, requestIndex);
        Instant start = Instant.now();
        long startNanos = System.nanoTime();
        try {
            PaymentClient.PaymentCallResult result = paymentClient.createPayment(body, idempotencyKey);
            Instant end = Instant.now();
            long latencyMs = elapsedMs(startNanos);
            PaymentResponseBody response = result.typedBody();
            String paymentId = response == null ? null : response.paymentId();
            String errorType = errorType(result.response().statusCode(), response);
            String errorMessage = errorMessage(result.response().body(), response);
            return new RequestObservation(
                    runId,
                    scenario.getScenarioId(),
                    iteration,
                    requestIndex,
                    requestId,
                    idempotencyKey,
                    ExperimentIds.eventId(paymentId),
                    start,
                    end,
                    latencyMs,
                    result.response().statusCode(),
                    isSuccess(result.response().statusCode(), response),
                    paymentId,
                    response != null && response.duplicate(),
                    errorType,
                    errorMessage,
                    scenario.getFraudMode(),
                    scenario.getResilienceMode(),
                    scenario.getIdempotencyMode(),
                    scenario.getConsumerMode(),
                    scenario.getConsumerFaultMode(),
                    scenario.getConcurrency(),
                    response == null ? null : response.fraudServiceCallCount(),
                    response == null ? null : response.retryCount(),
                    response == null ? null : response.paymentStatus(),
                    response == null ? null : response.finalOutcome(),
                    response == null ? null : response.conflictReason(),
                    result.rawBody());
        } catch (RuntimeException ex) {
            Instant end = Instant.now();
            long latencyMs = elapsedMs(startNanos);
            ObjectNode raw = JsonSupport.mapper().createObjectNode();
            raw.put("_error", ex.getMessage());
            String errorType = ex instanceof ServiceClientException serviceClientException
                    ? serviceClientException.errorType()
                    : ex.getClass().getSimpleName();
            return new RequestObservation(
                    runId,
                    scenario.getScenarioId(),
                    iteration,
                    requestIndex,
                    requestId,
                    idempotencyKey,
                    null,
                    start,
                    end,
                    latencyMs,
                    0,
                    false,
                    null,
                    false,
                    errorType,
                    ex.getMessage(),
                    scenario.getFraudMode(),
                    scenario.getResilienceMode(),
                    scenario.getIdempotencyMode(),
                    scenario.getConsumerMode(),
                    scenario.getConsumerFaultMode(),
                    scenario.getConcurrency(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    raw);
        }
    }

    private PaymentRequestBody requestBody(
            String runId,
            ScenarioDefinition scenario,
            String requestId,
            String idempotencyKey,
            int requestIndex) {
        BigDecimal amount = scenario.isChangedPayloadDuplicate() && requestIndex > 0
                ? payload.getChangedAmount()
                : payload.getAmount();
        return new PaymentRequestBody(
                requestId,
                runId,
                payload.getAccountId(),
                payload.getMerchantId(),
                amount,
                payload.getCurrency().toUpperCase(Locale.ROOT),
                idempotencyKey);
    }

    private RequestObservation unexpectedFailure(
            String runId,
            ScenarioDefinition scenario,
            int iteration,
            int requestIndex,
            Throwable cause) {
        Instant now = Instant.now();
        ObjectNode raw = JsonSupport.mapper().createObjectNode();
        raw.put("_error", cause == null ? "unknown" : cause.getMessage());
        return new RequestObservation(
                runId,
                scenario.getScenarioId(),
                iteration,
                requestIndex,
                ExperimentIds.requestId(runId, scenario, iteration, requestIndex),
                ExperimentIds.idempotencyKey(runId, scenario, iteration, requestIndex),
                null,
                now,
                now,
                0L,
                0,
                false,
                null,
                false,
                cause == null ? "EXECUTION_ERROR" : cause.getClass().getSimpleName(),
                cause == null ? "Unknown executor failure" : cause.getMessage(),
                scenario.getFraudMode(),
                scenario.getResilienceMode(),
                scenario.getIdempotencyMode(),
                scenario.getConsumerMode(),
                scenario.getConsumerFaultMode(),
                scenario.getConcurrency(),
                null,
                null,
                null,
                null,
                null,
                raw);
    }

    private static boolean isSuccess(int httpStatus, PaymentResponseBody response) {
        if (httpStatus < 200 || httpStatus >= 300 || response == null) {
            return false;
        }
        if ("FAILED".equalsIgnoreCase(response.paymentStatus())) {
            return false;
        }
        return response.errorCategory() == null || "NONE".equalsIgnoreCase(response.errorCategory());
    }

    private static String errorType(int httpStatus, PaymentResponseBody response) {
        if (response != null && response.errorCategory() != null && !"NONE".equalsIgnoreCase(response.errorCategory())) {
            return response.errorCategory();
        }
        if (httpStatus < 200 || httpStatus >= 300) {
            return "HTTP_" + httpStatus;
        }
        return null;
    }

    private static String errorMessage(String rawBody, PaymentResponseBody response) {
        if (response != null && response.conflictReason() != null && !response.conflictReason().isBlank()) {
            return response.conflictReason();
        }
        if (response != null && response.errorCategory() != null && !"NONE".equalsIgnoreCase(response.errorCategory())) {
            return response.errorCategory();
        }
        return null;
    }

    private static long elapsedMs(long startNanos) {
        return Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static void futuresCancel(ExecutorService executor) {
        executor.shutdownNow();
    }

    private static class RunnerThreadFactory implements ThreadFactory {
        private final String scenarioId;
        private final AtomicInteger sequence = new AtomicInteger();

        RunnerThreadFactory(String scenarioId) {
            this.scenarioId = scenarioId;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable);
            thread.setName("experiment-runner-" + scenarioId + "-" + sequence.incrementAndGet());
            thread.setDaemon(false);
            return thread;
        }
    }
}
