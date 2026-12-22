package com.saurabh.ExpenseTracker.messaging.outbox;

import com.saurabh.ExpenseTracker.entity.OutboxEvent;
import com.saurabh.ExpenseTracker.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Polls the outbox table and sends unpublished events to Kafka.
 *
 * Delivery is AT-LEAST-ONCE: if the app crashes after Kafka accepted a message but
 * before the row is marked published, the row is sent again on the next run.
 * Consumers therefore de-duplicate by eventId (see BudgetAlertService).
 *
 * Assumes a single backend instance. With several instances, two publishers could
 * pick the same rows; that would need row locking (SELECT ... FOR UPDATE SKIP LOCKED)
 * or a scheduler lock such as ShedLock.
 */
@Component
public class OutboxPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private static final long SEND_TIMEOUT_SECONDS = 30;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final int batchSize;

    public OutboxPublisher(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${app.outbox.batch-size:100}") int batchSize) {

        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${app.outbox.publish-interval-ms:1000}")
    public void publishPendingEvents() {

        List<OutboxEvent> pending =
                outboxEventRepository.findByPublishedAtIsNullOrderByIdAsc(
                        PageRequest.of(0, batchSize)
                );

        for (OutboxEvent event : pending) {
            try {
                // Wait for the broker's acknowledgement (acks=all) before marking it sent
                kafkaTemplate.send(
                        event.getTopic(),
                        event.getMessageKey(),
                        event.getPayload()
                ).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                event.markPublished();
                outboxEventRepository.save(event);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;

            } catch (Exception e) {
                event.recordFailure(e.getMessage());
                outboxEventRepository.save(event);

                log.warn(
                        "Outbox publish failed: eventId={}, attempts={}, error={}",
                        event.getEventId(),
                        event.getAttempts(),
                        e.getMessage()
                );

                // Stop this run so later events are not sent ahead of this one.
                // The next run retries from the same row.
                return;
            }
        }
    }
}
