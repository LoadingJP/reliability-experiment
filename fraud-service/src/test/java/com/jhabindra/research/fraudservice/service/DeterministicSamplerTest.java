package com.jhabindra.research.fraudservice.service;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicSamplerTest {

    @Test
    void sameInputsProduceSameFirstValue() {
        Random a = DeterministicSampler.forRequest(42L, "run-1", "req-1");
        Random b = DeterministicSampler.forRequest(42L, "run-1", "req-1");

        assertThat(a.nextLong()).isEqualTo(b.nextLong());
    }

    @Test
    void differentRequestIdsTypicallyProduceDifferentValues() {
        long v1 = DeterministicSampler.forRequest(42L, "run-1", "req-1").nextLong();
        long v2 = DeterministicSampler.forRequest(42L, "run-1", "req-2").nextLong();

        assertThat(v1).isNotEqualTo(v2);
    }

    @Test
    void differentSeedsProduceDifferentValues() {
        long v1 = DeterministicSampler.forRequest(1L, "run-1", "req-1").nextLong();
        long v2 = DeterministicSampler.forRequest(2L, "run-1", "req-1").nextLong();

        assertThat(v1).isNotEqualTo(v2);
    }

    @Test
    void differentRunIdsProduceDifferentValuesForSameRequestId() {
        long v1 = DeterministicSampler.forRequest(42L, "run-A", "req-1").nextLong();
        long v2 = DeterministicSampler.forRequest(42L, "run-B", "req-1").nextLong();

        assertThat(v1).isNotEqualTo(v2);
    }

    /**
     * The property that actually matters for the reproducibility requirement:
     * regardless of how many threads race to compute samples concurrently, and
     * regardless of the order in which they finish, each requestId's derived
     * value is identical to what a single-threaded, sequential computation
     * would produce. This would NOT hold for a single shared mutable Random.
     */
    @Test
    void resultsAreIdenticalUnderConcurrentExecutionRegardlessOfOrder() throws Exception {
        int requestCount = 500;
        long seed = 123L;
        String runId = "run-concurrency-test";

        long[] sequential = new long[requestCount];
        for (int i = 0; i < requestCount; i++) {
            sequential[i] = DeterministicSampler.forRequest(seed, runId, "req-" + i).nextLong();
        }

        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            java.util.List<Future<Long>> futures = IntStream.range(0, requestCount)
                    .mapToObj(i -> pool.submit(() -> DeterministicSampler.forRequest(seed, runId, "req-" + i).nextLong()))
                    .collect(Collectors.toList());

            for (int i = 0; i < requestCount; i++) {
                assertThat(futures.get(i).get()).isEqualTo(sequential[i]);
            }
        } finally {
            pool.shutdown();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }
}
