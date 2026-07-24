package com.jhabindra.research.experimentrunner.client;

public class ServiceClientException extends RuntimeException {

    private final String errorType;

    public ServiceClientException(String errorType, String message) {
        super(message);
        this.errorType = errorType;
    }

    public ServiceClientException(String errorType, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
    }

    public String errorType() {
        return errorType;
    }
}
