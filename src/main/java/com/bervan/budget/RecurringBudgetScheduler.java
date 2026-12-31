package com.bervan.budget;

import com.bervan.common.service.SystemUserExecutor;
import com.bervan.logging.JsonLogger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Scheduled job to automatically add recurring budget entries at the start of each month.
 * Also provides manual trigger via addRecurringForMonth().
 */
@Component
public class RecurringBudgetScheduler {

    private final JsonLogger log = JsonLogger.getLogger(getClass(), "budget");
    private final BudgetGridService budgetGridService;
    private final SystemUserExecutor systemUser;

    public RecurringBudgetScheduler(BudgetGridService budgetGridService,
                                    SystemUserExecutor systemUser) {
        this.budgetGridService = budgetGridService;
        this.systemUser = systemUser;
    }

    /**
     * Runs at 00:01 on the 1st day of every month
     * Copies all recurring entries to the new month
     */
    @Scheduled(cron = "0 1 0 1 * *")
    public void addRecurringEntriesForNewMonth() {
        systemUser.run(this::addRecurringForMonth);
    }

    public void addRecurringForMonth() {
        LocalDate today = LocalDate.now();
        log.info("Running recurring entries copy for month: {}", today.getMonth());

        try {
            budgetGridService.copyRecurringToAnotherDate(today);
            log.info("Successfully copied recurring entries for: {}", today.getMonth());
        } catch (Exception e) {
            log.error("Failed to copy recurring entries: {}", e.getMessage(), e);
        }
    }

}
