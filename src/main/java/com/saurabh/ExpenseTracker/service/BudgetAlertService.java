package com.saurabh.ExpenseTracker.service;

import com.saurabh.ExpenseTracker.entity.Category;
import com.saurabh.ExpenseTracker.entity.Notification;
import com.saurabh.ExpenseTracker.entity.NotificationType;
import com.saurabh.ExpenseTracker.entity.ProcessedEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEventType;
import com.saurabh.ExpenseTracker.repository.CategoryRepository;
import com.saurabh.ExpenseTracker.repository.ExpenseRepository;
import com.saurabh.ExpenseTracker.repository.NotificationRepository;
import com.saurabh.ExpenseTracker.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Business logic behind the "budget-alert-service" Kafka consumer.
 *
 * Rule: per category and month, create
 *  - one BUDGET_WARNING the first time spending reaches 80% of the budget
 *  - one BUDGET_EXCEEDED the first time spending goes over 100%
 *
 * The total is read from the database at processing time (not taken from the event),
 * so the result is correct even if events arrive late or are processed twice.
 */
@Service
public class BudgetAlertService {

    public static final String CONSUMER_GROUP = "budget-alert-service";

    static final BigDecimal WARNING_RATIO = new BigDecimal("0.80");

    private static final Logger log =
            LoggerFactory.getLogger(BudgetAlertService.class);

    private final ProcessedEventRepository processedEventRepository;
    private final CategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final NotificationRepository notificationRepository;

    public BudgetAlertService(
            ProcessedEventRepository processedEventRepository,
            CategoryRepository categoryRepository,
            ExpenseRepository expenseRepository,
            NotificationRepository notificationRepository) {

        this.processedEventRepository = processedEventRepository;
        this.categoryRepository = categoryRepository;
        this.expenseRepository = expenseRepository;
        this.notificationRepository = notificationRepository;
    }

    /**
     * One transaction: the notification (if any) and the processed-event marker are
     * committed together. If anything throws, both roll back and Kafka redelivers.
     */
    @Transactional
    public void handle(ExpenseEvent event) {

        if (processedEventRepository.existsByEventIdAndConsumer(
                event.eventId(), CONSUMER_GROUP)) {

            log.info("Skipping duplicate event: eventId={}", event.eventId());
            return;
        }

        // A delete only lowers the total, so it can never trigger a new alert
        if (event.eventType() != ExpenseEventType.DELETED) {
            checkBudget(event.categoryId(), YearMonth.from(event.date()));
        }

        processedEventRepository.save(
                new ProcessedEvent(event.eventId(), CONSUMER_GROUP)
        );
    }

    private void checkBudget(Long categoryId, YearMonth month) {

        Optional<Category> found = categoryRepository.findById(categoryId);

        if (found.isEmpty()) {
            // Category was deleted after the event was created
            log.info("Category {} no longer exists, no alert", categoryId);
            return;
        }

        Category category = found.get();

        BigDecimal total = expenseRepository.calculateMonthlyTotal(
                categoryId,
                month.atDay(1),
                month.plusMonths(1).atDay(1)
        );

        BigDecimal budget = category.getBudgetLimit();

        NotificationType type = alertLevel(total, budget);

        if (type == null) {
            return;
        }

        String monthKey = month.toString();

        // Already over budget this month: a warning would be a step backwards
        if (type == NotificationType.BUDGET_WARNING
                && notificationRepository.existsByCategoryIdAndMonthAndType(
                        categoryId, monthKey, NotificationType.BUDGET_EXCEEDED)) {
            return;
        }

        // This level already fired this month
        if (notificationRepository.existsByCategoryIdAndMonthAndType(
                categoryId, monthKey, type)) {
            return;
        }

        notificationRepository.save(
                new Notification(
                        category.getUser(),
                        categoryId,
                        category.getName(),
                        monthKey,
                        type,
                        buildMessage(type, category.getName(), monthKey, total, budget),
                        total,
                        budget
                )
        );

        log.info(
                "Created {} for categoryId={}, month={}, total={}, budget={}",
                type, categoryId, monthKey, total, budget
        );
    }

    // null = no alert
    static NotificationType alertLevel(BigDecimal total, BigDecimal budget) {

        if (total.compareTo(budget) > 0) {
            return NotificationType.BUDGET_EXCEEDED;
        }

        if (budget.signum() > 0
                && total.compareTo(budget.multiply(WARNING_RATIO)) >= 0) {
            return NotificationType.BUDGET_WARNING;
        }

        return null;
    }

    private static String buildMessage(
            NotificationType type,
            String categoryName,
            String month,
            BigDecimal total,
            BigDecimal budget) {

        String spent = money(total);
        String limit = money(budget);

        if (type == NotificationType.BUDGET_EXCEEDED) {
            return categoryName + " is over budget for " + month
                    + ": spent ₹" + spent + " of ₹" + limit + ".";
        }

        int percent = total.multiply(BigDecimal.valueOf(100))
                .divide(budget, 0, RoundingMode.DOWN)
                .intValue();

        return categoryName + " has used " + percent + "% of its ₹" + limit
                + " budget for " + month + " (spent ₹" + spent + ").";
    }

    private static String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
