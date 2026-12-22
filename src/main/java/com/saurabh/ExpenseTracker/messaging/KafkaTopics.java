package com.saurabh.ExpenseTracker.messaging;

public final class KafkaTopics {

    // All expense changes for a category share one topic and one key (categoryId),
    // so they land on the same partition and are consumed in order.
    public static final String EXPENSE_EVENTS = "expense-events";

    // Dead-letter topic: messages that still fail after retries end up here
    public static final String EXPENSE_EVENTS_DLT = EXPENSE_EVENTS + ".DLT";

    private KafkaTopics() {
    }
}
