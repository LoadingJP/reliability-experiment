package com.jhabindra.research.paymentservice.service;

import com.jhabindra.research.paymentservice.model.PaymentRequest;

public interface PaymentEventPublisher {
    void publish(String paymentId, PaymentRequest request);
}
