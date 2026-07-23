package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Map;

public class PaymentAdminClient extends BaseHttpClient {

    public PaymentAdminClient(String baseUrl, Duration requestTimeout) {
        super(baseUrl, requestTimeout);
    }

    public JsonNode setResilienceMode(String mode) {
        HttpResponseData response = post("/admin/resilience-mode", Map.of("mode", mode));
        requireSuccess(response, "Set Payment Service resilience mode");
        return readTree(response);
    }

    public JsonNode setIdempotencyMode(String mode) {
        HttpResponseData response = post("/admin/idempotency-mode", Map.of("mode", mode));
        requireSuccess(response, "Set Payment Service idempotency mode");
        return readTree(response);
    }

    public JsonNode resilienceMode() {
        HttpResponseData response = get("/admin/resilience-mode");
        requireSuccess(response, "Read Payment Service resilience mode");
        return readTree(response);
    }

    public JsonNode idempotencyMode() {
        HttpResponseData response = get("/admin/idempotency-mode");
        requireSuccess(response, "Read Payment Service idempotency mode");
        return readTree(response);
    }

    public JsonNode status(String runId, String idempotencyKey) {
        Map<String, String> query = new java.util.LinkedHashMap<>();
        query.put("runId", runId);
        query.put("idempotencyKey", idempotencyKey);
        HttpResponseData response = get("/admin/status", query);
        requireSuccess(response, "Read Payment Service status");
        return readTree(response);
    }
}
