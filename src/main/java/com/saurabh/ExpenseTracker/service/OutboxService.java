package com.saurabh.ExpenseTracker.service;

import com.saurabh.ExpenseTracker.entity.OutboxEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.messaging.KafkaTopics;
import com.saurabh.ExpenseTracker.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final JsonMapper jsonMapper;

    public OutboxService(
            OutboxEventRepository outboxEventRepository,
            JsonMapper jsonMapper) {

        this.outboxEventRepository = outboxEventRepository;
        this.jsonMapper = jsonMapper;
    }

    /**
     * MANDATORY: must be called inside the caller's transaction (e.g. createExpense),
     * otherwise it fails fast. That's what guarantees the business row and the
     * outbox row are committed together.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(ExpenseEvent event) {

        String payload = jsonMapper.writeValueAsString(event);

        outboxEventRepository.save(
                new OutboxEvent(
                        event.eventId(),
                        KafkaTopics.EXPENSE_EVENTS,
                        // Key = categoryId: same category -> same partition -> ordered
                        String.valueOf(event.categoryId()),
                        event.eventType().name(),
                        payload
                )
        );
    }
}
