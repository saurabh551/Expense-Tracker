package com.saurabh.ExpenseTracker;

import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEventType;
import com.saurabh.ExpenseTracker.messaging.InvalidEventException;
import com.saurabh.ExpenseTracker.messaging.expense.ExpenseEventParser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpenseEventParserTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final ExpenseEventParser parser = new ExpenseEventParser(jsonMapper);

    @Test
    void roundTripsAnEventThroughJson() {
        ExpenseEvent original = new ExpenseEvent(
                "3f2a1c9e-0000-4000-8000-000000000001",
                ExpenseEventType.CREATED,
                ExpenseEvent.SCHEMA_VERSION,
                Instant.parse("2026-12-23T10:15:30Z"),
                7L, 100L, 1L,
                new BigDecimal("1500.00"),
                LocalDate.of(2026, 12, 20),
                "Dinner",
                null, null
        );

        String json = jsonMapper.writeValueAsString(original);

        assertEquals(original, parser.parse(json));
    }

    @Test
    void ignoresUnknownFieldsForForwardCompatibility() {
        String json = """
                {"eventId":"e1","eventType":"CREATED","schemaVersion":1,
                 "categoryId":1,"date":"2026-12-20","amount":10,
                 "someFutureField":"ignored"}
                """;

        assertEquals("e1", parser.parse(json).eventId());
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(InvalidEventException.class, () -> parser.parse("{not json"));
    }

    @Test
    void rejectsUnknownSchemaVersion() {
        String json = """
                {"eventId":"e1","eventType":"CREATED","schemaVersion":2,
                 "categoryId":1,"date":"2026-12-20"}
                """;

        assertThrows(InvalidEventException.class, () -> parser.parse(json));
    }

    @Test
    void rejectsMissingRequiredFields() {
        String json = """
                {"eventType":"CREATED","schemaVersion":1,"categoryId":1}
                """;

        assertThrows(InvalidEventException.class, () -> parser.parse(json));
    }

    @Test
    void rejectsUnknownEventType() {
        String json = """
                {"eventId":"e1","eventType":"ARCHIVED","schemaVersion":1,
                 "categoryId":1,"date":"2026-12-20"}
                """;

        assertThrows(InvalidEventException.class, () -> parser.parse(json));
    }

    @Test
    void rejectsUpdatedEventWithoutPreviousValues() {
        String json = """
                {"eventId":"e1","eventType":"UPDATED","schemaVersion":1,
                 "categoryId":1,"date":"2026-12-20"}
                """;

        assertThrows(InvalidEventException.class, () -> parser.parse(json));
    }
}
