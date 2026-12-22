package com.saurabh.ExpenseTracker.dto;

import com.saurabh.ExpenseTracker.entity.Notification;
import com.saurabh.ExpenseTracker.entity.NotificationType;

import java.math.BigDecimal;
import java.time.Instant;

public record NotificationResponse(
        Long id,
        NotificationType type,
        Long categoryId,
        String categoryName,
        String month,
        String message,
        BigDecimal monthlyTotal,
        BigDecimal budgetLimit,
        boolean read,
        Instant createdAt
) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getCategoryId(),
                n.getCategoryName(),
                n.getMonth(),
                n.getMessage(),
                n.getMonthlyTotal(),
                n.getBudgetLimit(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
