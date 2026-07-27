package com.jhabindra.research.experimentrunner.config;

public class ScenarioDefinition {

    private String scenarioId;
    private ScenarioFamily family = ScenarioFamily.BASELINE;
    private String comparisonGroup;
    private String fraudMode = "NORMAL";
    private String resilienceMode = "BASELINE";
    private String idempotencyMode = "NONE";
    private String consumerMode = "IDEMPOTENT";
    private String consumerFaultMode = "NORMAL";
    private int requestCount;
    private int concurrency;
    private int iterations;
    private int warmupCount;
    private IdempotencyKeyStrategy idempotencyKeyStrategy = IdempotencyKeyStrategy.NONE;
    private boolean changedPayloadDuplicate;
    private boolean dockerOnly;
    private boolean requiresEventConsumer = true;
    private boolean requiresExternalRestart;

    public void applyDefaults(RunnerSettings runner) {
        if (requestCount <= 0) {
            requestCount = Math.max(1, runner.getRequestCount());
        }
        if (concurrency <= 0) {
            concurrency = Math.max(1, runner.getConcurrency());
        }
        if (iterations <= 0) {
            iterations = Math.max(1, runner.getIterations());
        }
        if (warmupCount < 0) {
            warmupCount = 0;
        }
        if (warmupCount == 0) {
            warmupCount = Math.max(0, runner.getWarmupCount());
        }
        if (scenarioId == null || scenarioId.isBlank()) {
            scenarioId = family.name().toLowerCase().replace('_', '-');
        }
    }

    public String getScenarioId() {
        return scenarioId;
    }

    public void setScenarioId(String scenarioId) {
        this.scenarioId = scenarioId;
    }

    public ScenarioFamily getFamily() {
        return family;
    }

    public void setFamily(ScenarioFamily family) {
        this.family = family;
    }

    public String getComparisonGroup() {
        return comparisonGroup;
    }

    public void setComparisonGroup(String comparisonGroup) {
        this.comparisonGroup = comparisonGroup;
    }

    public String getFraudMode() {
        return fraudMode;
    }

    public void setFraudMode(String fraudMode) {
        this.fraudMode = fraudMode;
    }

    public String getResilienceMode() {
        return resilienceMode;
    }

    public void setResilienceMode(String resilienceMode) {
        this.resilienceMode = resilienceMode;
    }

    public String getIdempotencyMode() {
        return idempotencyMode;
    }

    public void setIdempotencyMode(String idempotencyMode) {
        this.idempotencyMode = idempotencyMode;
    }

    public String getConsumerMode() {
        return consumerMode;
    }

    public void setConsumerMode(String consumerMode) {
        this.consumerMode = consumerMode;
    }

    public String getConsumerFaultMode() {
        return consumerFaultMode;
    }

    public void setConsumerFaultMode(String consumerFaultMode) {
        this.consumerFaultMode = consumerFaultMode;
    }

    public int getRequestCount() {
        return requestCount;
    }

    public void setRequestCount(int requestCount) {
        this.requestCount = requestCount;
    }

    public int getConcurrency() {
        return concurrency;
    }

    public void setConcurrency(int concurrency) {
        this.concurrency = concurrency;
    }

    public int getIterations() {
        return iterations;
    }

    public void setIterations(int iterations) {
        this.iterations = iterations;
    }

    public int getWarmupCount() {
        return warmupCount;
    }

    public void setWarmupCount(int warmupCount) {
        this.warmupCount = warmupCount;
    }

    public IdempotencyKeyStrategy getIdempotencyKeyStrategy() {
        return idempotencyKeyStrategy;
    }

    public void setIdempotencyKeyStrategy(IdempotencyKeyStrategy idempotencyKeyStrategy) {
        this.idempotencyKeyStrategy = idempotencyKeyStrategy;
    }

    public boolean isChangedPayloadDuplicate() {
        return changedPayloadDuplicate;
    }

    public void setChangedPayloadDuplicate(boolean changedPayloadDuplicate) {
        this.changedPayloadDuplicate = changedPayloadDuplicate;
    }

    public boolean isDockerOnly() {
        return dockerOnly;
    }

    public void setDockerOnly(boolean dockerOnly) {
        this.dockerOnly = dockerOnly;
    }

    public boolean isRequiresEventConsumer() {
        return requiresEventConsumer;
    }

    public void setRequiresEventConsumer(boolean requiresEventConsumer) {
        this.requiresEventConsumer = requiresEventConsumer;
    }

    public boolean isRequiresExternalRestart() {
        return requiresExternalRestart;
    }

    public void setRequiresExternalRestart(boolean requiresExternalRestart) {
        this.requiresExternalRestart = requiresExternalRestart;
    }
}
