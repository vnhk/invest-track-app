package com.bervan.budget;

import com.bervan.common.service.SystemUserExecutor;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class RecurringBudgetSchedulerTest {
    @Test
    void manualCopyNeverBorrowsTheScheduledIdentity() {
        var budget = mock(BudgetGridService.class);
        var system = mock(SystemUserExecutor.class);
        var scheduler = new RecurringBudgetScheduler(budget, system);
        scheduler.addRecurringForMonth();
        verifyNoInteractions(system);
        verify(budget).copyRecurringToAnotherDate(any());
        scheduler.addRecurringEntriesForNewMonth();
        verify(system).run(any());
        verifyNoMoreInteractions(budget);
    }
}
