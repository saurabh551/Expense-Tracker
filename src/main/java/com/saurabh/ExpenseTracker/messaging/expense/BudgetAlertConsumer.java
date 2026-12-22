package com.saurabh.ExpenseTracker.messaging.expense;

import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.messaging.KafkaTopics;
import com.saurabh.ExpenseTracker.service.BudgetAlertService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumer group "budget-alert-service": turns expense events into budget alerts.
 *
 * If handle() throws, the offset is not committed; DefaultErrorHandler retries and
 * finally sends the record to expense-events.DLT.
 */
@Component
public class BudgetAlertConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(BudgetAlertConsumer.class);

    private final ExpenseEventParser parser;
    private final BudgetAlertService budgetAlertService;

    public BudgetAlertConsumer(
            ExpenseEventParser parser,
            BudgetAlertService budgetAlertService) {

        this.parser = parser;
        this.budgetAlertService = budgetAlertService;
    }

    @KafkaListener(
            topics = KafkaTopics.EXPENSE_EVENTS,
            groupId = BudgetAlertService.CONSUMER_GROUP
    )
    public void onExpenseEvent(ConsumerRecord<String, String> record) {

        ExpenseEvent event = parser.parse(record.value());

        log.debug(
                "Budget check: eventId={}, type={}, partition={}, offset={}",
                event.eventId(),
                event.eventType(),
                record.partition(),
                record.offset()
        );

        budgetAlertService.handle(event);
    }
}
