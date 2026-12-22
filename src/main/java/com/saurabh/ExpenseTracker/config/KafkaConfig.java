package com.saurabh.ExpenseTracker.config;

import com.saurabh.ExpenseTracker.messaging.InvalidEventException;
import com.saurabh.ExpenseTracker.messaging.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

/**
 * Producer, consumer and listener factories come from Spring Boot auto-configuration
 * (spring.kafka.* in application.properties). This class only adds what Boot can't
 * know: our topics and how failed messages are handled.
 */
@Configuration
public class KafkaConfig {

    private static final int PARTITIONS = 3;

    // Created on startup by Boot's KafkaAdmin if it doesn't exist yet
    @Bean
    public NewTopic expenseEventsTopic() {
        return TopicBuilder.name(KafkaTopics.EXPENSE_EVENTS)
                .partitions(PARTITIONS)
                .replicas(1)
                .build();
    }

    // Same partition count: a failed record goes to the same partition number in the DLT
    @Bean
    public NewTopic expenseEventsDltTopic() {
        return TopicBuilder.name(KafkaTopics.EXPENSE_EVENTS_DLT)
                .partitions(PARTITIONS)
                .replicas(1)
                .build();
    }

    /**
     * Picked up automatically by Boot's listener container factory.
     *
     * A failing record is retried 3 times with exponential back-off (1s, 2s, 4s).
     * If it still fails, it is published to "<topic>.DLT" and the consumer moves on,
     * so one bad message can't block the partition forever.
     * InvalidEventException is never retried: a malformed message won't fix itself.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, exception) -> new TopicPartition(
                                record.topic() + ".DLT",
                                record.partition()
                        )
                );

        ExponentialBackOffWithMaxRetries backOff =
                new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1_000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(10_000L);

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(recoverer, backOff);

        errorHandler.addNotRetryableExceptions(InvalidEventException.class);

        return errorHandler;
    }
}
