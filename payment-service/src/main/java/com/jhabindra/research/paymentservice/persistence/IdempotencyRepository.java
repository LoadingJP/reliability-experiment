package com.jhabindra.research.paymentservice.persistence;

import com.jhabindra.research.paymentservice.idempotency.IdempotencyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from IdempotencyRecord r where r.idempotencyKey = :idempotencyKey")
    Optional<IdempotencyRecord> findByIdempotencyKeyForUpdate(@Param("idempotencyKey") String idempotencyKey);

    boolean existsByIdempotencyKeyAndOwnerTokenAndStatus(String idempotencyKey, String ownerToken, IdempotencyStatus status);

    long countByIdempotencyKey(String idempotencyKey);
}
