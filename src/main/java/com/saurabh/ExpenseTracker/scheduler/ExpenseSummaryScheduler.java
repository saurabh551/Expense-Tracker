
package com.saurabh.ExpenseTracker.scheduler;

import com.saurabh.ExpenseTracker.repository.ExpenseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

@Component
public class ExpenseSummaryScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(ExpenseSummaryScheduler.class);

    private final ExpenseRepository expenseRepository;

    public ExpenseSummaryScheduler(ExpenseRepository expenseRepository) {
        this.expenseRepository = expenseRepository;
    }
//    @Scheduled(fixedRate = 60000)
    @Scheduled(cron = "0 0 0 * * *")
    public void generateDailyExpenseSummary() {
        LocalDate yesterday = LocalDate.now().minusDays(1);

        BigDecimal total =
                expenseRepository.calculateTotalForDate(yesterday);

        log.info(
                "Daily expense summary: date={}, totalExpenses={}",
                yesterday,
                total
        );
    }
}
