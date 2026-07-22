package com.jhabindra.research.eventconsumer.model;

public enum FaultMode {
    NORMAL,
    PROCESSING_DELAY,
    INTERMITTENT_FAILURE,
    FAIL_BEFORE_PROCESSING,
    FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT
}
