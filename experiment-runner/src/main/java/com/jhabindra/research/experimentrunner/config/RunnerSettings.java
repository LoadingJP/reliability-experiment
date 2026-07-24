package com.jhabindra.research.experimentrunner.config;

public class RunnerSettings {

    private String runId;
    private String outputDirectory = "results";
    private int requestCount = 10;
    private int concurrency = 1;
    private int iterations = 1;
    private int warmupCount = 0;
    private long healthTimeoutMillis = 30000L;
    private long healthPollMillis = 500L;
    private long requestTimeoutMillis = 10000L;
    private long delayBetweenScenariosMillis = 250L;
    private boolean dockerScenariosEnabled = false;

    public String getRunId() {
        return runId;
    }

    public void setRunId(String runId) {
        this.runId = runId;
    }

    public String getOutputDirectory() {
        return outputDirectory;
    }

    public void setOutputDirectory(String outputDirectory) {
        this.outputDirectory = outputDirectory;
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

    public long getHealthTimeoutMillis() {
        return healthTimeoutMillis;
    }

    public void setHealthTimeoutMillis(long healthTimeoutMillis) {
        this.healthTimeoutMillis = healthTimeoutMillis;
    }

    public long getHealthPollMillis() {
        return healthPollMillis;
    }

    public void setHealthPollMillis(long healthPollMillis) {
        this.healthPollMillis = healthPollMillis;
    }

    public long getRequestTimeoutMillis() {
        return requestTimeoutMillis;
    }

    public void setRequestTimeoutMillis(long requestTimeoutMillis) {
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    public long getDelayBetweenScenariosMillis() {
        return delayBetweenScenariosMillis;
    }

    public void setDelayBetweenScenariosMillis(long delayBetweenScenariosMillis) {
        this.delayBetweenScenariosMillis = delayBetweenScenariosMillis;
    }

    public boolean isDockerScenariosEnabled() {
        return dockerScenariosEnabled;
    }

    public void setDockerScenariosEnabled(boolean dockerScenariosEnabled) {
        this.dockerScenariosEnabled = dockerScenariosEnabled;
    }
}
