package com.jhabindra.research.paymentservice.fraud;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import com.jhabindra.research.paymentservice.metrics.PaymentMetrics;
import com.jhabindra.research.paymentservice.model.ErrorCategory;
import com.jhabindra.research.paymentservice.model.FraudDecision;
import org.apache.hc.client5.http.ConnectTimeoutException;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ConnectionRequestTimeoutException;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class FraudClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final PaymentServiceProperties properties;
    private final PaymentMetrics metrics;
    private final URI fraudUri;

    public FraudClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            PaymentServiceProperties properties,
            PaymentMetrics metrics) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.metrics = metrics;
        this.fraudUri = URI.create(properties.getFraud().getBaseUrl() + properties.getFraud().getCheckPath());
    }

    public FraudCheckResponse check(
            FraudCheckRequest request,
            boolean timeoutEnabled,
            AtomicInteger fraudCallCount) {
        fraudCallCount.incrementAndGet();
        long startNanos = System.nanoTime();
        try {
            HttpPost post = new HttpPost(fraudUri);
            post.setConfig(requestConfig(timeoutEnabled));
            post.setEntity(new StringEntity(objectMapper.writeValueAsString(request), ContentType.APPLICATION_JSON));
            try (CloseableHttpResponse response = (CloseableHttpResponse) httpClient.executeOpen(null, post, null)) {
                return handleResponse(response);
            }
        } catch (JsonProcessingException e) {
            throw new FraudClientException(
                    ErrorCategory.UNEXPECTED_INTERNAL_FAILURE, false, null, "Could not serialize fraud request", e);
        } catch (ConnectionRequestTimeoutException e) {
            throw new FraudClientException(
                    ErrorCategory.CONNECTION_ACQUISITION_TIMEOUT, true, null,
                    "Timed out waiting for an HTTP client connection", e);
        } catch (ConnectException e) {
            throw new FraudClientException(
                    ErrorCategory.CONNECTION_REFUSED, true, null, "Fraud Service connection refused", e);
        } catch (ConnectTimeoutException e) {
            throw new FraudClientException(
                    ErrorCategory.CONNECT_TIMEOUT, true, null, "Timed out connecting to Fraud Service", e);
        } catch (SocketTimeoutException e) {
            throw new FraudClientException(
                    ErrorCategory.RESPONSE_TIMEOUT, true, null, "Timed out waiting for Fraud Service response", e);
        } catch (IOException e) {
            throw new FraudClientException(
                    ErrorCategory.UNEXPECTED_INTERNAL_FAILURE, true, null,
                    "Unexpected Fraud Service client I/O failure: " + e.getClass().getSimpleName(), e);
        } finally {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
            metrics.recordFraudClientLatency(elapsedMs);
        }
    }

    private FraudCheckResponse handleResponse(ClassicHttpResponse response) throws IOException {
        int status = response.getCode();
        String body;
        try {
            body = response.getEntity() == null
                    ? ""
                    : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        } catch (ParseException e) {
            throw new FraudClientException(
                    ErrorCategory.MALFORMED_DOWNSTREAM_RESPONSE,
                    false,
                    status,
                    "Fraud Service response entity could not be parsed",
                    e);
        }
        if (status >= 200 && status < 300) {
            return parseSuccessfulResponse(body);
        }
        if (status >= 500) {
            throw new FraudClientException(
                    ErrorCategory.DOWNSTREAM_HTTP_5XX,
                    retryableStatus(status),
                    status,
                    "Fraud Service returned HTTP " + status,
                    null);
        }
        throw new FraudClientException(
                ErrorCategory.DOWNSTREAM_HTTP_4XX,
                false,
                status,
                "Fraud Service returned non-retryable HTTP " + status,
                null);
    }

    private FraudCheckResponse parseSuccessfulResponse(String body) throws JsonProcessingException {
        JsonNode node = objectMapper.readTree(body);
        String requestId = text(node, "requestId");
        String decision = text(node, "fraudDecision");
        if (requestId == null || decision == null) {
            throw new FraudClientException(
                    ErrorCategory.MALFORMED_DOWNSTREAM_RESPONSE,
                    false,
                    null,
                    "Fraud Service response is missing requestId or fraudDecision",
                    null);
        }
        try {
            return new FraudCheckResponse(
                    requestId,
                    FraudDecision.valueOf(decision),
                    text(node, "faultMode"),
                    node.path("faultInjected").asBoolean(false),
                    node.path("processingLatencyMs").asLong(-1),
                    node.path("configuredDelayMs").asLong(-1));
        } catch (IllegalArgumentException e) {
            throw new FraudClientException(
                    ErrorCategory.MALFORMED_DOWNSTREAM_RESPONSE,
                    false,
                    null,
                    "Fraud Service response has invalid fraudDecision '" + decision + "'",
                    e);
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private boolean retryableStatus(int status) {
        Set<Integer> retryableStatuses = properties.getRetry().getRetryableHttpStatuses();
        return retryableStatuses != null && retryableStatuses.contains(status);
    }

    private RequestConfig requestConfig(boolean timeoutEnabled) {
        PaymentServiceProperties.Client client = properties.getClient();
        Duration responseTimeout = timeoutEnabled
                ? client.getResponseTimeout()
                : client.getRelaxedResponseTimeout();
        return RequestConfig.custom()
                .setConnectionRequestTimeout(timeout(client.getConnectionRequestTimeout()))
                .setConnectTimeout(timeout(client.getConnectTimeout()))
                .setResponseTimeout(timeout(responseTimeout))
                .build();
    }

    private Timeout timeout(Duration duration) {
        return Timeout.ofMilliseconds(Math.max(1, duration.toMillis()));
    }
}
