package com.saurabh.ExpenseTracker.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Budget alert created by the Kafka consumer.
 *
 * The unique constraint (category, month, type) means each alert level fires at most
 * once per category per month, even if the same event is processed twice.
 */
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_notification_category_month_type",
                columnNames = {"category_id", "budget_month", "type"}
        ),
        indexes = @Index(
                name = "idx_notifications_user_created",
                columnList = "user_id, created_at"
        )
)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Plain column, no foreign key: alert history must not block deleting a category
    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    // Snapshot of the name when the alert was created
    @Column(name = "category_name", nullable = false, length = 100)
    private String categoryName;

    // "YYYY-MM"
    @Column(name = "budget_month", nullable = false, length = 7)
    private String month;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Column(nullable = false, length = 300)
    private String message;

    @Column(name = "monthly_total", nullable = false)
    private BigDecimal monthlyTotal;

    @Column(name = "budget_limit", nullable = false)
    private BigDecimal budgetLimit;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(
            User user,
            Long categoryId,
            String categoryName,
            String month,
            NotificationType type,
            String message,
            BigDecimal monthlyTotal,
            BigDecimal budgetLimit) {

        this.user = user;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.month = month;
        this.type = type;
        this.message = message;
        this.monthlyTotal = monthlyTotal;
        this.budgetLimit = budgetLimit;
        this.read = false;
        this.createdAt = Instant.now();
    }

    public void markRead() {
        this.read = true;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public String getMonth() {
        return month;
    }

    public NotificationType getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    public BigDecimal getMonthlyTotal() {
        return monthlyTotal;
    }

    public BigDecimal getBudgetLimit() {
        return budgetLimit;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
