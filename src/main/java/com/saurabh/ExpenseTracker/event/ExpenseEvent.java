package com.saurabh.ExpenseTracker.event;

import com.saurabh.ExpenseTracker.entity.Expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Domain event sent to the Kafka topic "expense-events" (through the outbox).
 *
 * This record is the message contract between producer and consumers:
 * - eventId       unique per event; consumers use it to skip duplicates
 * - eventType     CREATED / UPDATED / DELETED (one topic keeps them in order per category)
 * - schemaVersion bump on a breaking change so consumers can reject what they don't understand
 *
 * Adding a new optional field is non-breaking: consumers ignore unknown fields.
 */
public record ExpenseEvent(
        String eventId,
        ExpenseEventType eventType,
        int schemaVersion,
        Instant occurredAt,
        Long userId,
        Long expenseId,
        Long categoryId,
        BigDecimal amount,
        LocalDate date,
        String description,
        // Only set for UPDATED: where the expense was before the change
        Long previousCategoryId,
        LocalDate previousDate
) {

    public static final int SCHEMA_VERSION = 1;

    public static ExpenseEvent created(Expense expense) {
        return of(ExpenseEventType.CREATED, expense, null, null);
    }

    public static ExpenseEvent updated(
            Expense expense,
            Long previousCategoryId,
            LocalDate previousDate) {
        return of(ExpenseEventType.UPDATED, expense, previousCategoryId, previousDate);
    }

    public static ExpenseEvent deleted(Expense expense) {
        return of(ExpenseEventType.DELETED, expense, null, null);
    }

    private static ExpenseEvent of(
            ExpenseEventType type,
            Expense expense,
            Long previousCategoryId,
            LocalDate previousDate) {

        return new ExpenseEvent(
                UUID.randomUUID().toString(),
                type,
                SCHEMA_VERSION,
                Instant.now(),
                expense.getCategory().getUser().getId(),
                expense.getId(),
                expense.getCategory().getId(),
                expense.getAmount(),
                expense.getDate(),
                expense.getDescription(),
                previousCategoryId,
                previousDate
        );
    }
}
