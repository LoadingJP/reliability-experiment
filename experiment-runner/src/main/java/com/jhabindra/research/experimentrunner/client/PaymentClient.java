package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.jhabindra.research.experimentrunner.model.PaymentRequestBody;
import com.jhabindra.research.experimentrunner.model.PaymentResponseBody;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

public class PaymentClient extends BaseHttpClient {

    public PaymentClient(String baseUrl, Duration requestTimeout) {
        super(baseUrl, requestTimeout);
    }

    public PaymentCallResult createPayment(PaymentRequestBody request, String idempotencyKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            headers.put("Idempotency-Key", idempotencyKey);
        }
        HttpResponseData response = postJson("/payments", request, headers);
        JsonNode raw = readTree(response);
        PaymentResponseBody typed = null;
        if (raw.isObject()) {
            typed = mapper.convertValue(raw, PaymentResponseBody.class);
        }
        return new PaymentCallResult(response, raw, typed);
    }

    public record PaymentCallResult(
            HttpResponseData response,
            JsonNode rawBody,
            PaymentResponseBody typedBody) {
    }
}
