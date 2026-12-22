package com.saurabh.ExpenseTracker.repository;

import com.saurabh.ExpenseTracker.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository
        extends JpaRepository<ProcessedEvent, Long> {

    boolean existsByEventIdAndConsumer(String eventId, String consumer);
}
