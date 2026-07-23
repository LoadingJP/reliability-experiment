package com.jhabindra.research.eventconsumer.repository;

import com.jhabindra.research.eventconsumer.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {
    boolean existsByEventId(String eventId);

    long countByEventId(String eventId);
}
