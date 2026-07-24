package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jhabindra.research.experimentrunner.client.ActuatorClient;
import com.jhabindra.research.experimentrunner.client.EventConsumerAdminClient;
import com.jhabindra.research.experimentrunner.client.FraudAdminClient;
import com.jhabindra.research.experimentrunner.client.JsonSupport;
import com.jhabindra.research.experimentrunner.client.PaymentAdminClient;
import com.jhabindra.research.experimentrunner.client.ServiceClientException;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public class MetricSnapshots {

    private final ActuatorClient fraudActuator;
    private final ActuatorClient paymentActuator;
    private final ActuatorClient eventConsumerActuator;
    private final FraudAdminClient fraudAdmin;
    private final PaymentAdminClient paymentAdmin;
    private final EventConsumerAdminClient eventConsumerAdmin;

    public MetricSnapshots(
            ActuatorClient fraudActuator,
            ActuatorClient paymentActuator,
            ActuatorClient eventConsumerActuator,
            FraudAdminClient fraudAdmin,
            PaymentAdminClient paymentAdmin,
            EventConsumerAdminClient eventConsumerAdmin) {
        this.fraudActuator = fraudActuator;
        this.paymentActuator = paymentActuator;
        this.eventConsumerActuator = eventConsumerActuator;
        this.fraudAdmin = fraudAdmin;
        this.paymentAdmin = paymentAdmin;
        this.eventConsumerAdmin = eventConsumerAdmin;
    }

    public MetricSnapshot capture(String runId, String scenarioId, String phase, String idempotencyKey, String eventId) {
        return new MetricSnapshot(
                runId,
                scenarioId,
                phase,
                Instant.now(),
                safeMetrics(fraudActuator),
                safeMetrics(paymentActuator),
                safeMetrics(eventConsumerActuator),
                fraudStatus(),
                paymentStatus(runId, idempotencyKey),
                eventConsumerStatus(eventId));
    }

    public static MetricSnapshot empty(String runId, String scenarioId, String phase) {
        ObjectNode unavailable = JsonSupport.mapper().createObjectNode().put("available", false);
        return new MetricSnapshot(
                runId,
                scenarioId,
                phase,
                Instant.now(),
                Map.of(),
                Map.of(),
                Map.of(),
                unavailable,
                unavailable,
                unavailable);
    }

    private Map<String, JsonNode> safeMetrics(ActuatorClient client) {
        try {
            return client.metrics();
        } catch (RuntimeException ex) {
            Map<String, JsonNode> error = new LinkedHashMap<>();
            ObjectNode node = JsonSupport.mapper().createObjectNode();
            node.put("_error", errorMessage(ex));
            error.put("_collection_error", node);
            return error;
        }
    }

    private JsonNode fraudStatus() {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        try {
            node.set("mode", fraudAdmin.mode());
            node.set("config", fraudAdmin.config());
        } catch (RuntimeException ex) {
            node.put("_error", errorMessage(ex));
        }
        return node;
    }

    private JsonNode paymentStatus(String runId, String idempotencyKey) {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        try {
            node.set("resilienceMode", paymentAdmin.resilienceMode());
            node.set("idempotencyMode", paymentAdmin.idempotencyMode());
            node.set("status", paymentAdmin.status(runId, idempotencyKey));
        } catch (RuntimeException ex) {
            node.put("_error", errorMessage(ex));
        }
        return node;
    }

    private JsonNode eventConsumerStatus(String eventId) {
        ObjectNode node = JsonSupport.mapper().createObjectNode();
        try {
            node.set("mode", eventConsumerAdmin.mode());
            node.set("faultMode", eventConsumerAdmin.faultMode());
            node.set("status", eventConsumerAdmin.status(eventId));
        } catch (RuntimeException ex) {
            node.put("_error", errorMessage(ex));
        }
        return node;
    }

    private static String errorMessage(RuntimeException ex) {
        if (ex instanceof ServiceClientException serviceClientException) {
            return serviceClientException.errorType() + ": " + serviceClientException.getMessage();
        }
        return ex.getClass().getSimpleName() + ": " + ex.getMessage();
    }
}
