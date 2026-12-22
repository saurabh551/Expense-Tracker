package com.saurabh.ExpenseTracker.controller;

import com.saurabh.ExpenseTracker.dto.NotificationListResponse;
import com.saurabh.ExpenseTracker.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public NotificationListResponse getMyNotifications() {
        return notificationService.getMyNotifications();
    }

    // PUT, not PATCH: the CORS config only allows GET/POST/PUT/DELETE/OPTIONS
    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAsRead(@PathVariable Long id) {
        notificationService.markAsRead(id);
    }

    @PutMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllAsRead() {
        notificationService.markAllAsRead();
    }
}
