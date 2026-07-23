package com.jhabindra.research.eventconsumer.repository;

import com.jhabindra.research.eventconsumer.model.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {
    boolean existsByEventId(String eventId);

    long countByEventId(String eventId);
}
