package com.saurabh.ExpenseTracker.dto;

import java.util.List;

public record NotificationListResponse(
        // 20 most recent, newest first
        List<NotificationResponse> notifications,
        long unreadCount
) {
}
