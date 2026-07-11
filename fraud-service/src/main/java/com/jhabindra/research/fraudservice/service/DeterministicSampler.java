package com.jhabindra.research.fraudservice.service;

import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * Produces a deterministic {@link Random} instance for a single request,
 * derived only from (experiment seed, run ID, request ID) -- never from
 * shared mutable state and never from invocation order.
 *
 * <p>A single shared {@code Random} instance mutates on every {@code
 * nextInt()}/{@code nextLong()} call, so under concurrent load the sequence
 * of values handed to individual requests depends on the order in which
 * threads happen to reach the RNG -- which is not reproducible. This class
 * avoids that entirely: each request computes its own seed independently
 * from stable inputs, so the same (seed, runId, requestId) always produces
 * the same delay or failure decision, regardless of how many other requests
 * are in flight or in what order they arrive.
 */
public final class DeterministicSampler {

    private DeterministicSampler() {
    }

    public static Random forRequest(long experimentSeed, String runId, String requestId) {
        long h = mix64(experimentSeed);
        h = mix64(h ^ stableHash(runId));
        h = mix64(h ^ stableHash(requestId));
        return new Random(h);
    }

    /**
     * FNV-1a 64-bit hash. Used instead of {@link String#hashCode()} so the
     * derivation is documented and portable, even though {@code
     * String.hashCode()} is itself specified and stable across JDKs.
     */
    private static long stableHash(String value) {
        String s = value == null ? "" : value;
        long hash = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            hash ^= (b & 0xffL);
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    /** SplitMix64 finalizer -- a well-studied 64-bit bit mixer. */
    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
}
