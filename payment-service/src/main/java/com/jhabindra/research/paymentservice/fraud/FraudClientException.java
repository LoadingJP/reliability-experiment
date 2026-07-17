package com.jhabindra.research.paymentservice.fraud;

import com.jhabindra.research.paymentservice.model.ErrorCategory;

public class FraudClientException extends RuntimeException {

    private final ErrorCategory category;
    private final boolean retryable;
    private final Integer httpStatus;

    public FraudClientException(ErrorCategory category, boolean retryable, String message) {
        this(category, retryable, null, message, null);
    }

    public FraudClientException(
            ErrorCategory category,
            boolean retryable,
            Integer httpStatus,
            String message,
            Throwable cause) {
        super(message, cause);
        this.category = category;
        this.retryable = retryable;
        this.httpStatus = httpStatus;
    }

    public ErrorCategory category() {
        return category;
    }

    public boolean retryable() {
        return retryable;
    }

    public Integer httpStatus() {
        return httpStatus;
    }
}
