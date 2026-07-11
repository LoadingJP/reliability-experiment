package com.jhabindra.research.fraudservice.model;

/**
 * Fault modes supported by the Fraud Service.
 *
 * <p>Each mode is a distinct, independently reasoned-about failure archetype
 * rather than a single generic "inject latency" knob, so that experiments can
 * isolate which real-world condition produces which downstream effect.
 *
 * <p><b>What these modes do and do not model:</b> {@code SLOW}, {@code
 * VARIABLE_LATENCY}, and {@code TIMEOUT} inject delay via {@link
 * Thread#sleep}. This models a waiting / I/O-bound gray failure -- the
 * request-handling thread is occupied and unavailable for other work, but it
 * consumes negligible CPU while sleeping. This is a deliberate and narrow
 * model. It does NOT model CPU saturation, garbage-collection pressure,
 * database lock contention, disk I/O contention, or any other latency source
 * that keeps the CPU busy while a request is in flight. Conclusions in the
 * research this testbed supports are scoped to the waiting/I/O-bound case
 * unless a separate fault mechanism is added and evaluated.
 *
 * <p><b>What {@code UNAVAILABLE} is NOT:</b> true process unavailability
 * (connection refused / connection reset) cannot be produced by this
 * application returning an error while it is still alive and accepting
 * connections -- that is a live service answering "no". Genuine process
 * unavailability is produced externally, by the experiment scripts stopping
 * or killing the Fraud Service JVM (see {@code scripts/}), so that the
 * Payment Service's HTTP client experiences a real connection failure. This
 * enum therefore does not contain an UNAVAILABLE value; {@link #HTTP_ERROR}
 * is the in-process analogue ("alive, but answering with an error"), and
 * process-level unavailability is a script-level fault-injection mechanism,
 * not a FraudMode.
 */
public enum FraudMode {

    /** Low, stable latency. Represents a healthy dependency. No fault is injected. */
    NORMAL,

    /** A configurable fixed latency, applied to every request. Represents sustained gray failure. */
    SLOW,

    /** Latency drawn independently per request from a configurable range. Deterministic given (seed, runId, requestId). */
    VARIABLE_LATENCY,

    /**
     * A configurable percentage of requests receive an injected HTTP error response instead of a
     * fraud decision; the remaining fraction behaves as NORMAL. The per-request decision is
     * deterministic given (seed, runId, requestId), not shared mutable random state.
     */
    INTERMITTENT_FAILURE,

    /**
     * The service is alive, accepts the connection, and deliberately returns a configurable 5xx
     * response after NORMAL-latency processing. This is an in-process error injection, distinct
     * from process-level unavailability -- see class-level Javadoc.
     */
    HTTP_ERROR,

    /**
     * Latency deliberately set to a fixed, configurable duration intended by the experiment
     * operator to exceed the caller's configured attempt timeout. The Fraud Service does not
     * read, import, or derive the Payment Service's timeout configuration in any way -- it only
     * sleeps for {@code timeoutModeLatencyMs}. Whether a given request actually times out is
     * determined entirely by the caller's own timeout setting, which is independent of this mode.
     */
    TIMEOUT;

    public static FraudMode from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Fraud mode must not be blank");
        }
        try {
            return Enum.valueOf(FraudMode.class, value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unsupported fraud mode '" + value + "'. Valid values: NORMAL, SLOW, "
                            + "VARIABLE_LATENCY, INTERMITTENT_FAILURE, HTTP_ERROR, TIMEOUT");
        }
    }
}
