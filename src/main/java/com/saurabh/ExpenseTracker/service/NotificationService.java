package com.saurabh.ExpenseTracker.service;

import com.saurabh.ExpenseTracker.dto.NotificationListResponse;
import com.saurabh.ExpenseTracker.dto.NotificationResponse;
import com.saurabh.ExpenseTracker.entity.Notification;
import com.saurabh.ExpenseTracker.entity.User;
import com.saurabh.ExpenseTracker.exception.ResourceNotFoundException;
import com.saurabh.ExpenseTracker.repository.NotificationRepository;
import com.saurabh.ExpenseTracker.repository.UserRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository) {

        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse getMyNotifications() {

        User user = getCurrentUser();

        return new NotificationListResponse(
                notificationRepository
                        .findTop20ByUserOrderByCreatedAtDesc(user)
                        .stream()
                        .map(NotificationResponse::from)
                        .toList(),
                notificationRepository.countByUserAndReadFalse(user)
        );
    }

    @Transactional
    public void markAsRead(Long id) {

        Notification notification = notificationRepository
                .findByIdAndUser(id, getCurrentUser())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Notification not found with id: " + id));

        notification.markRead();
    }

    @Transactional
    public void markAllAsRead() {
        notificationRepository.markAllRead(getCurrentUser());
    }

    private User getCurrentUser() {

        String username = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        return userRepository.findByUsername(username)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found: " + username));
    }
}
