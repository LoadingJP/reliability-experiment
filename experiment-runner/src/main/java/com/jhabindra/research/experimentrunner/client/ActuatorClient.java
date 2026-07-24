package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class ActuatorClient extends BaseHttpClient {

    public ActuatorClient(String baseUrl, Duration requestTimeout) {
        super(baseUrl, requestTimeout);
    }

    public boolean isHealthy() {
        HttpResponseData response = get("/actuator/health");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return false;
        }
        JsonNode node = readTree(response);
        return "UP".equalsIgnoreCase(node.path("status").asText());
    }

    public JsonNode info() {
        HttpResponseData response = get("/actuator/info");
        if (response.statusCode() == 404) {
            return mapper.createObjectNode().put("available", false);
        }
        requireSuccess(response, "Read actuator info");
        return readTree(response);
    }

    public Map<String, JsonNode> metrics() {
        HttpResponseData root = get("/actuator/metrics");
        requireSuccess(root, "Read actuator metrics index");
        JsonNode rootNode = readTree(root);
        Map<String, JsonNode> metrics = new LinkedHashMap<>();
        Iterator<JsonNode> names = rootNode.path("names").elements();
        while (names.hasNext()) {
            String name = names.next().asText();
            HttpResponseData metric = get("/actuator/metrics/" + name);
            if (metric.statusCode() >= 200 && metric.statusCode() < 300) {
                metrics.put(name, readTree(metric));
            } else {
                ObjectNode error = mapper.createObjectNode();
                error.put("status", metric.statusCode());
                error.put("body", metric.body());
                metrics.put(name, error);
            }
        }
        return metrics;
    }
}
