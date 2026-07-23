package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Map;

public class EventConsumerAdminClient extends BaseHttpClient {

    public EventConsumerAdminClient(String baseUrl, Duration requestTimeout) {
        super(baseUrl, requestTimeout);
    }

    public JsonNode setMode(String mode) {
        HttpResponseData response = post("/admin/mode", Map.of("mode", mode));
        requireSuccess(response, "Set Event Consumer mode");
        return readTree(response);
    }

    public JsonNode setFaultMode(String mode) {
        HttpResponseData response = post("/admin/fault-mode", Map.of("mode", mode));
        requireSuccess(response, "Set Event Consumer fault mode");
        return readTree(response);
    }

    public JsonNode mode() {
        HttpResponseData response = get("/admin/mode");
        requireSuccess(response, "Read Event Consumer mode");
        return readTree(response);
    }

    public JsonNode faultMode() {
        HttpResponseData response = get("/admin/fault-mode");
        requireSuccess(response, "Read Event Consumer fault mode");
        return readTree(response);
    }

    public JsonNode status(String eventId) {
        Map<String, String> query = new java.util.LinkedHashMap<>();
        query.put("eventId", eventId);
        HttpResponseData response = get("/admin/status", query);
        requireSuccess(response, "Read Event Consumer status");
        return readTree(response);
    }
}
