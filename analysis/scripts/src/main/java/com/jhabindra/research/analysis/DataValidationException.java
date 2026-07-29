package com.jhabindra.research.analysis;

final class DataValidationException extends RuntimeException {
    DataValidationException(String message) {
        super(message);
    }

    DataValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
