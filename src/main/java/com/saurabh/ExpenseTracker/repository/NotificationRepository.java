package com.saurabh.ExpenseTracker.repository;

import com.saurabh.ExpenseTracker.entity.Notification;
import com.saurabh.ExpenseTracker.entity.NotificationType;
import com.saurabh.ExpenseTracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository
        extends JpaRepository<Notification, Long> {

    boolean existsByCategoryIdAndMonthAndType(
            Long categoryId,
            String month,
            NotificationType type
    );

    List<Notification> findTop20ByUserOrderByCreatedAtDesc(User user);

    long countByUserAndReadFalse(User user);

    // Ownership check: only the user's own notifications
    Optional<Notification> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.read = true
            WHERE n.user = :user
            AND n.read = false
            """)
    int markAllRead(@Param("user") User user);
}
