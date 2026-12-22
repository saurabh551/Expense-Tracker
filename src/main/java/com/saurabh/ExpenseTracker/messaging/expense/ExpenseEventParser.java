package com.saurabh.ExpenseTracker.messaging.expense;

import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEventType;
import com.saurabh.ExpenseTracker.messaging.InvalidEventException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the raw JSON from Kafka into an ExpenseEvent.
 *
 * Parsing here (instead of in a Kafka deserializer) means a malformed message is an
 * ordinary exception in the listener: the error handler sends it to the DLT instead
 * of the consumer getting stuck re-reading it (a "poison pill").
 */
@Component
public class ExpenseEventParser {

    private final JsonMapper jsonMapper;

    public ExpenseEventParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public ExpenseEvent parse(String json) {

        if (json == null || json.isBlank()) {
            throw new InvalidEventException("Empty expense event");
        }

        ExpenseEvent event;

        try {
            event = jsonMapper.readValue(json, ExpenseEvent.class);
        } catch (JacksonException e) {
            throw new InvalidEventException("Malformed expense event JSON", e);
        }

        if (event.schemaVersion() != ExpenseEvent.SCHEMA_VERSION) {
            throw new InvalidEventException(
                    "Unsupported expense event schemaVersion: " + event.schemaVersion());
        }

        if (event.eventId() == null
                || event.eventType() == null
                || event.categoryId() == null
                || event.date() == null) {
            throw new InvalidEventException("Expense event is missing required fields");
        }

        if (event.eventType() == ExpenseEventType.UPDATED
                && (event.previousCategoryId() == null || event.previousDate() == null)) {
            throw new InvalidEventException("UPDATED event is missing previous values");
        }

        return event;
    }
}
