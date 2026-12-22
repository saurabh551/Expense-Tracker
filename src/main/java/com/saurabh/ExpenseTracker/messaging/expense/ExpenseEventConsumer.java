package com.saurabh.ExpenseTracker.messaging.expense;

import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.messaging.KafkaTopics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumer group "expense-activity-log": logs every expense event.
 *
 * It reads the SAME topic as BudgetAlertConsumer but in a different consumer group,
 * so each group receives every message and keeps its own offsets (fan-out).
 * Logging is naturally idempotent, so it doesn't need duplicate checks.
 */
@Component
public class ExpenseEventConsumer {

    public static final String CONSUMER_GROUP = "expense-activity-log";

    private static final Logger log =
            LoggerFactory.getLogger(ExpenseEventConsumer.class);

    private final ExpenseEventParser parser;

    public ExpenseEventConsumer(ExpenseEventParser parser) {
        this.parser = parser;
    }

    @KafkaListener(
            topics = KafkaTopics.EXPENSE_EVENTS,
            groupId = CONSUMER_GROUP
    )
    public void onExpenseEvent(ConsumerRecord<String, String> record) {

        ExpenseEvent event = parser.parse(record.value());

        log.info(
                "Expense {}: eventId={}, expenseId={}, categoryId={}, amount={}, partition={}, offset={}",
                event.eventType(),
                event.eventId(),
                event.expenseId(),
                event.categoryId(),
                event.amount(),
                record.partition(),
                record.offset()
        );
    }
}
