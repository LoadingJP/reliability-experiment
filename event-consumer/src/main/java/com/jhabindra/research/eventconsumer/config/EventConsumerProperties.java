package com.jhabindra.research.eventconsumer.config;

import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.FaultMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "event.consumer")
public class EventConsumerProperties {

    private ConsumerMode mode = ConsumerMode.IDEMPOTENT;
    private FaultMode faultMode = FaultMode.NORMAL;
    private String topic = "payment-events";
    private long processingDelayMs = 0L;
    private int intermittentFailureRate = 0;
    private boolean failAfterLedgerWriteOnce = true;
    private long retryBackoffMs = 250L;

    public ConsumerMode getMode() {
        return mode;
    }

    public void setMode(ConsumerMode mode) {
        this.mode = mode;
    }

    public FaultMode getFaultMode() {
        return faultMode;
    }

    public void setFaultMode(FaultMode faultMode) {
        this.faultMode = faultMode;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public long getProcessingDelayMs() {
        return processingDelayMs;
    }

    public void setProcessingDelayMs(long processingDelayMs) {
        this.processingDelayMs = processingDelayMs;
    }

    public int getIntermittentFailureRate() {
        return intermittentFailureRate;
    }

    public void setIntermittentFailureRate(int intermittentFailureRate) {
        this.intermittentFailureRate = intermittentFailureRate;
    }

    public boolean isFailAfterLedgerWriteOnce() {
        return failAfterLedgerWriteOnce;
    }

    public void setFailAfterLedgerWriteOnce(boolean failAfterLedgerWriteOnce) {
        this.failAfterLedgerWriteOnce = failAfterLedgerWriteOnce;
    }

    public long getRetryBackoffMs() {
        return retryBackoffMs;
    }

    public void setRetryBackoffMs(long retryBackoffMs) {
        this.retryBackoffMs = retryBackoffMs;
    }
}
