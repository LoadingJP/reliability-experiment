package com.jhabindra.research.fraudservice.web;

import java.math.BigDecimal;

/**
 * Partial update payload for {@code POST /admin/config}. Any field left null
 * retains its current value; this lets experiment scripts change a single
 * parameter (e.g. just {@code slowLatencyMs}) without resending the entire
 * configuration.
 */
public record FraudConfigUpdateRequest(
        Long normalLatencyMs,
        Long slowLatencyMs,
        Long variableLatencyMinMs,
        Long variableLatencyMaxMs,
        Integer intermittentFailurePercent,
        Long timeoutModeLatencyMs,
        Integer httpErrorStatusCode,
        Boolean businessRuleEnabled,
        BigDecimal businessRuleAmountThreshold,
        Long randomSeed,
        String runId) {
}
