package com.jhabindra.research.paymentservice.config;

import com.jhabindra.research.paymentservice.idempotency.IdempotencyMode;
import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;

@ConfigurationProperties(prefix = "payment")
public class PaymentServiceProperties {

    private ResilienceMode resilienceMode = ResilienceMode.BASELINE;
    private AblationCell ablationCell = AblationCell.NONE;
    private Fraud fraud = new Fraud();
    private Client client = new Client();
    private Retry retry = new Retry();
    private CircuitBreaker circuitBreaker = new CircuitBreaker();
    private Bulkhead bulkhead = new Bulkhead();
    private Idempotency idempotency = new Idempotency();

    public ResilienceMode getResilienceMode() {
        return resilienceMode;
    }

    public void setResilienceMode(ResilienceMode resilienceMode) {
        this.resilienceMode = resilienceMode;
    }

    public AblationCell getAblationCell() {
        return ablationCell;
    }

    public void setAblationCell(AblationCell ablationCell) {
        this.ablationCell = ablationCell;
    }

    public Fraud getFraud() {
        return fraud;
    }

    public void setFraud(Fraud fraud) {
        this.fraud = fraud;
    }

    public Client getClient() {
        return client;
    }

    public void setClient(Client client) {
        this.client = client;
    }

    public Retry getRetry() {
        return retry;
    }

    public void setRetry(Retry retry) {
        this.retry = retry;
    }

    public CircuitBreaker getCircuitBreaker() {
        return circuitBreaker;
    }

    public void setCircuitBreaker(CircuitBreaker circuitBreaker) {
        this.circuitBreaker = circuitBreaker;
    }

    public Bulkhead getBulkhead() {
        return bulkhead;
    }

    public void setBulkhead(Bulkhead bulkhead) {
        this.bulkhead = bulkhead;
    }

    public Idempotency getIdempotency() {
        return idempotency;
    }

    public void setIdempotency(Idempotency idempotency) {
        this.idempotency = idempotency;
    }

    public static class Idempotency {
        private IdempotencyMode mode = IdempotencyMode.NONE;
        private Duration staleAfter = Duration.ofMinutes(5);
        private Duration inProgressWaitTimeout = Duration.ofSeconds(2);
        private Duration inProgressPollInterval = Duration.ofMillis(25);

        public IdempotencyMode getMode() {
            return mode;
        }

        public void setMode(IdempotencyMode mode) {
            this.mode = mode;
        }

        public Duration getStaleAfter() {
            return staleAfter;
        }

        public void setStaleAfter(Duration staleAfter) {
            this.staleAfter = staleAfter;
        }

        public Duration getInProgressWaitTimeout() {
            return inProgressWaitTimeout;
        }

        public void setInProgressWaitTimeout(Duration inProgressWaitTimeout) {
            this.inProgressWaitTimeout = inProgressWaitTimeout;
        }

        public Duration getInProgressPollInterval() {
            return inProgressPollInterval;
        }

        public void setInProgressPollInterval(Duration inProgressPollInterval) {
            this.inProgressPollInterval = inProgressPollInterval;
        }
    }

    public static class Fraud {
        private String baseUrl = "http://localhost:8081";
        private String checkPath = "/fraud/check";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getCheckPath() {
            return checkPath;
        }

        public void setCheckPath(String checkPath) {
            this.checkPath = checkPath;
        }
    }

    public static class Client {
        private int maxTotalConnections = 50;
        private int maxConnectionsPerRoute = 50;
        private Duration connectionRequestTimeout = Duration.ofMillis(250);
        private Duration connectTimeout = Duration.ofMillis(500);
        private Duration responseTimeout = Duration.ofMillis(1000);
        private Duration relaxedResponseTimeout = Duration.ofSeconds(30);

        public int getMaxTotalConnections() {
            return maxTotalConnections;
        }

        public void setMaxTotalConnections(int maxTotalConnections) {
            this.maxTotalConnections = maxTotalConnections;
        }

        public int getMaxConnectionsPerRoute() {
            return maxConnectionsPerRoute;
        }

        public void setMaxConnectionsPerRoute(int maxConnectionsPerRoute) {
            this.maxConnectionsPerRoute = maxConnectionsPerRoute;
        }

        public Duration getConnectionRequestTimeout() {
            return connectionRequestTimeout;
        }

        public void setConnectionRequestTimeout(Duration connectionRequestTimeout) {
            this.connectionRequestTimeout = connectionRequestTimeout;
        }

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getResponseTimeout() {
            return responseTimeout;
        }

        public void setResponseTimeout(Duration responseTimeout) {
            this.responseTimeout = responseTimeout;
        }

        public Duration getRelaxedResponseTimeout() {
            return relaxedResponseTimeout;
        }

        public void setRelaxedResponseTimeout(Duration relaxedResponseTimeout) {
            this.relaxedResponseTimeout = relaxedResponseTimeout;
        }
    }

    public static class Retry {
        private int maxAttempts = 3;
        private Duration fixedDelay = Duration.ofMillis(100);
        private Duration initialDelay = Duration.ofMillis(100);
        private double multiplier = 2.0;
        private double jitterFactor = 0.25;
        private Set<Integer> retryableHttpStatuses = new LinkedHashSet<>(Set.of(500, 502, 503, 504));

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getFixedDelay() {
            return fixedDelay;
        }

        public void setFixedDelay(Duration fixedDelay) {
            this.fixedDelay = fixedDelay;
        }

        public Duration getInitialDelay() {
            return initialDelay;
        }

        public void setInitialDelay(Duration initialDelay) {
            this.initialDelay = initialDelay;
        }

        public double getMultiplier() {
            return multiplier;
        }

        public void setMultiplier(double multiplier) {
            this.multiplier = multiplier;
        }

        public double getJitterFactor() {
            return jitterFactor;
        }

        public void setJitterFactor(double jitterFactor) {
            this.jitterFactor = jitterFactor;
        }

        public Set<Integer> getRetryableHttpStatuses() {
            return retryableHttpStatuses;
        }

        public void setRetryableHttpStatuses(Set<Integer> retryableHttpStatuses) {
            this.retryableHttpStatuses = retryableHttpStatuses;
        }
    }

    public static class CircuitBreaker {
        private SlidingWindowType slidingWindowType = SlidingWindowType.COUNT_BASED;
        private int slidingWindowSize = 10;
        private int minimumNumberOfCalls = 5;
        private float failureRateThreshold = 50.0f;
        private float slowCallRateThreshold = 100.0f;
        private Duration slowCallDurationThreshold = Duration.ofSeconds(2);
        private Duration waitDurationInOpenState = Duration.ofSeconds(5);
        private int permittedNumberOfCallsInHalfOpenState = 2;

        public SlidingWindowType getSlidingWindowType() {
            return slidingWindowType;
        }

        public void setSlidingWindowType(SlidingWindowType slidingWindowType) {
            this.slidingWindowType = slidingWindowType;
        }

        public int getSlidingWindowSize() {
            return slidingWindowSize;
        }

        public void setSlidingWindowSize(int slidingWindowSize) {
            this.slidingWindowSize = slidingWindowSize;
        }

        public int getMinimumNumberOfCalls() {
            return minimumNumberOfCalls;
        }

        public void setMinimumNumberOfCalls(int minimumNumberOfCalls) {
            this.minimumNumberOfCalls = minimumNumberOfCalls;
        }

        public float getFailureRateThreshold() {
            return failureRateThreshold;
        }

        public void setFailureRateThreshold(float failureRateThreshold) {
            this.failureRateThreshold = failureRateThreshold;
        }

        public float getSlowCallRateThreshold() {
            return slowCallRateThreshold;
        }

        public void setSlowCallRateThreshold(float slowCallRateThreshold) {
            this.slowCallRateThreshold = slowCallRateThreshold;
        }

        public Duration getSlowCallDurationThreshold() {
            return slowCallDurationThreshold;
        }

        public void setSlowCallDurationThreshold(Duration slowCallDurationThreshold) {
            this.slowCallDurationThreshold = slowCallDurationThreshold;
        }

        public Duration getWaitDurationInOpenState() {
            return waitDurationInOpenState;
        }

        public void setWaitDurationInOpenState(Duration waitDurationInOpenState) {
            this.waitDurationInOpenState = waitDurationInOpenState;
        }

        public int getPermittedNumberOfCallsInHalfOpenState() {
            return permittedNumberOfCallsInHalfOpenState;
        }

        public void setPermittedNumberOfCallsInHalfOpenState(int permittedNumberOfCallsInHalfOpenState) {
            this.permittedNumberOfCallsInHalfOpenState = permittedNumberOfCallsInHalfOpenState;
        }
    }

    public static class Bulkhead {
        private int maxConcurrentCalls = 25;
        private Duration maxWaitDuration = Duration.ZERO;

        public int getMaxConcurrentCalls() {
            return maxConcurrentCalls;
        }

        public void setMaxConcurrentCalls(int maxConcurrentCalls) {
            this.maxConcurrentCalls = maxConcurrentCalls;
        }

        public Duration getMaxWaitDuration() {
            return maxWaitDuration;
        }

        public void setMaxWaitDuration(Duration maxWaitDuration) {
            this.maxWaitDuration = maxWaitDuration;
        }
    }
}
