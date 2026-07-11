package com.jhabindra.research.fraudservice.model;

/**
 * Response fields deliberately distinguish the business fraud decision from
 * whatever fault behavior the currently active mode injected, so that a
 * reliability experiment can never misread a legitimate fraud rejection as a
 * reliability failure or vice versa.
 *
 * @param requestId          echoes the effective request identifier used for this call
 * @param fraudDecision       APPROVE or REJECT -- the business decision, independent of fault mode.
 *                            Always APPROVE unless {@code businessRuleEnabled=true} and the
 *                            configured amount threshold is exceeded.
 * @param faultMode           the fault mode active when this request was processed
 * @param faultInjected       true if this response represents an injected fault (i.e. the
 *                            request would not have received this outcome under NORMAL mode)
 * @param processingLatencyMs actual measured handler duration for this request, in milliseconds
 * @param configuredDelayMs   the delay the active mode was configured to apply for this request
 *                            (useful for auditing VARIABLE_LATENCY's per-request sampled value)
 */
public record FraudCheckResponse(
        String requestId,
        Decision fraudDecision,
        FraudMode faultMode,
        boolean faultInjected,
        long processingLatencyMs,
        long configuredDelayMs) {

    public enum Decision { APPROVE, REJECT }
}
