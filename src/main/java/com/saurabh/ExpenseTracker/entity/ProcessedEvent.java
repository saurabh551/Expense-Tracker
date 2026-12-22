package com.saurabh.ExpenseTracker.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Remembers which events a consumer has already handled (idempotent consumer).
 *
 * Kafka delivers at-least-once, and the outbox may send an event twice, so the same
 * eventId can arrive again. It is saved in the same transaction as the consumer's
 * side effect: if the side effect is committed, so is this marker.
 */
@Entity
@Table(
        name = "processed_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_processed_event_consumer",
                columnNames = {"event_id", "consumer"}
        )
)
public class ProcessedEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 36)
    private String eventId;

    // Consumer group name: each consumer de-duplicates independently
    @Column(nullable = false, length = 100)
    private String consumer;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedEvent() {
    }

    public ProcessedEvent(String eventId, String consumer) {
        this.eventId = eventId;
        this.consumer = consumer;
        this.processedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public String getConsumer() {
        return consumer;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
