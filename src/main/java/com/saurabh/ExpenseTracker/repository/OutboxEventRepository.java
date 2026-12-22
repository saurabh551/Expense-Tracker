package com.saurabh.ExpenseTracker.repository;

import com.saurabh.ExpenseTracker.entity.OutboxEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, Long> {

    // Oldest unsent events first, so Kafka receives them in the order they happened
    List<OutboxEvent> findByPublishedAtIsNullOrderByIdAsc(Pageable pageable);
}
