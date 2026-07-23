package com.jhabindra.research.paymentservice.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {
    long countByRunId(String runId);

    long countByIdempotencyKey(String idempotencyKey);
}
