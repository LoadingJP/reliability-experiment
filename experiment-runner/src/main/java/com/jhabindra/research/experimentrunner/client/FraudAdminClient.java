package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Map;

public class FraudAdminClient extends BaseHttpClient {

    public FraudAdminClient(String baseUrl, Duration requestTimeout) {
        super(baseUrl, requestTimeout);
    }

    public JsonNode setMode(String mode) {
        HttpResponseData response = post("/admin/mode", Map.of("mode", mode));
        requireSuccess(response, "Set Fraud Service mode");
        return readTree(response);
    }

    public JsonNode mode() {
        HttpResponseData response = get("/admin/mode");
        requireSuccess(response, "Read Fraud Service mode");
        return readTree(response);
    }

    public JsonNode config() {
        HttpResponseData response = get("/admin/config");
        requireSuccess(response, "Read Fraud Service config");
        return readTree(response);
    }
}
