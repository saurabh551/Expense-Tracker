package com.saurabh.ExpenseTracker;

import com.saurabh.ExpenseTracker.entity.Category;
import com.saurabh.ExpenseTracker.entity.Notification;
import com.saurabh.ExpenseTracker.entity.NotificationType;
import com.saurabh.ExpenseTracker.entity.ProcessedEvent;
import com.saurabh.ExpenseTracker.entity.User;
import com.saurabh.ExpenseTracker.event.ExpenseEvent;
import com.saurabh.ExpenseTracker.event.ExpenseEventType;
import com.saurabh.ExpenseTracker.repository.CategoryRepository;
import com.saurabh.ExpenseTracker.repository.ExpenseRepository;
import com.saurabh.ExpenseTracker.repository.NotificationRepository;
import com.saurabh.ExpenseTracker.repository.ProcessedEventRepository;
import com.saurabh.ExpenseTracker.service.BudgetAlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BudgetAlertServiceTest {

    private static final long CATEGORY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 10);
    private static final String MONTH = "2026-12";

    private ProcessedEventRepository processedEventRepository;
    private CategoryRepository categoryRepository;
    private ExpenseRepository expenseRepository;
    private NotificationRepository notificationRepository;

    private BudgetAlertService service;

    @BeforeEach
    void setUp() {
        processedEventRepository = mock(ProcessedEventRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        expenseRepository = mock(ExpenseRepository.class);
        notificationRepository = mock(NotificationRepository.class);

        service = new BudgetAlertService(
                processedEventRepository,
                categoryRepository,
                expenseRepository,
                notificationRepository
        );

        Category food = new Category("Food", new BigDecimal("5000"), new User());
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(food));
    }

    @Test
    void createsWarningWhenSpendingReaches80Percent() {
        givenMonthlyTotal("4000");

        service.handle(event("e1", ExpenseEventType.CREATED));

        Notification saved = savedNotification();
        assertEquals(NotificationType.BUDGET_WARNING, saved.getType());
        assertEquals(MONTH, saved.getMonth());
        assertTrue(saved.getMessage().contains("80%"));
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void createsExceededWhenSpendingGoesOverBudget() {
        givenMonthlyTotal("5000.01");

        service.handle(event("e1", ExpenseEventType.CREATED));

        assertEquals(NotificationType.BUDGET_EXCEEDED, savedNotification().getType());
    }

    @Test
    void spendingExactlyAtBudgetIsOnlyAWarning() {
        givenMonthlyTotal("5000");

        service.handle(event("e1", ExpenseEventType.UPDATED));

        assertEquals(NotificationType.BUDGET_WARNING, savedNotification().getType());
    }

    @Test
    void noAlertBelow80Percent() {
        givenMonthlyTotal("3999.99");

        service.handle(event("e1", ExpenseEventType.CREATED));

        verify(notificationRepository, never()).save(any());
        // Still marked as processed
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void sameAlertLevelFiresOnlyOncePerMonth() {
        givenMonthlyTotal("4500");
        when(notificationRepository.existsByCategoryIdAndMonthAndType(
                CATEGORY_ID, MONTH, NotificationType.BUDGET_WARNING)).thenReturn(true);

        service.handle(event("e2", ExpenseEventType.CREATED));

        verify(notificationRepository, never()).save(any());
    }

    @Test
    void noWarningAfterBudgetWasAlreadyExceeded() {
        givenMonthlyTotal("4500");
        when(notificationRepository.existsByCategoryIdAndMonthAndType(
                CATEGORY_ID, MONTH, NotificationType.BUDGET_EXCEEDED)).thenReturn(true);

        service.handle(event("e2", ExpenseEventType.UPDATED));

        verify(notificationRepository, never()).save(any());
    }

    @Test
    void duplicateEventIsSkipped() {
        when(processedEventRepository.existsByEventIdAndConsumer(
                "e1", BudgetAlertService.CONSUMER_GROUP)).thenReturn(true);

        service.handle(event("e1", ExpenseEventType.CREATED));

        verifyNoInteractions(expenseRepository, notificationRepository);
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void deleteEventNeverCreatesAlert() {
        service.handle(event("e1", ExpenseEventType.DELETED));

        verifyNoInteractions(expenseRepository, notificationRepository);
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void deletedCategoryIsIgnored() {
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.empty());

        service.handle(event("e1", ExpenseEventType.CREATED));

        verify(notificationRepository, never()).save(any());
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }

    @Test
    void zeroBudgetWithSpendingIsExceeded() {
        Category free = new Category("Gifts", BigDecimal.ZERO, new User());
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(free));
        givenMonthlyTotal("10");

        service.handle(event("e1", ExpenseEventType.CREATED));

        assertEquals(NotificationType.BUDGET_EXCEEDED, savedNotification().getType());
    }

    private void givenMonthlyTotal(String total) {
        when(expenseRepository.calculateMonthlyTotal(
                eq(CATEGORY_ID),
                eq(LocalDate.of(2026, 12, 1)),
                eq(LocalDate.of(2027, 1, 1))
        )).thenReturn(new BigDecimal(total));
    }

    private Notification savedNotification() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        return captor.getValue();
    }

    private static ExpenseEvent event(String eventId, ExpenseEventType type) {
        boolean updated = type == ExpenseEventType.UPDATED;
        return new ExpenseEvent(
                eventId,
                type,
                ExpenseEvent.SCHEMA_VERSION,
                Instant.now(),
                7L,
                100L,
                CATEGORY_ID,
                new BigDecimal("500"),
                DATE,
                "Dinner",
                updated ? CATEGORY_ID : null,
                updated ? DATE : null
        );
    }
}
