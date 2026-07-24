package com.jhabindra.research.experimentrunner.core;

import com.jhabindra.research.experimentrunner.client.ActuatorClient;
import com.jhabindra.research.experimentrunner.client.ServiceClientException;

import java.time.Duration;
import java.time.Instant;

public class HealthGate {

    private final Duration timeout;
    private final Duration pollInterval;

    public HealthGate(Duration timeout, Duration pollInterval) {
        this.timeout = timeout;
        this.pollInterval = pollInterval;
    }

    public void waitForHealthy(String serviceName, ActuatorClient client) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        ServiceClientException lastException = null;
        while (Instant.now().isBefore(deadline)) {
            try {
                if (client.isHealthy()) {
                    return;
                }
            } catch (ServiceClientException ex) {
                lastException = ex;
            }
            Thread.sleep(pollInterval.toMillis());
        }
        String detail = lastException == null ? "health did not become UP" : lastException.getMessage();
        throw new IllegalStateException(serviceName + " health check timed out: " + detail);
    }
}
