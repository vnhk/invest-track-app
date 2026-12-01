package com.bervan.budget.entry;

import com.bervan.common.search.SearchService;
import com.bervan.common.service.BaseService;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import com.bervan.logging.JsonLogger;

import java.util.List;
import java.util.UUID;

// Low-Code START
@Service
public class BudgetEntryService extends BaseService<UUID, BudgetEntry> {

    private final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");
    private final BudgetEntryRepository budgetEntryRepository;

    public BudgetEntryService(BudgetEntryRepository repository, SearchService searchService) {
        super(repository, searchService);
        this.budgetEntryRepository = repository;
    }

    public List<BudgetEntry> loadRecurringBetween(LocalDate fromDate, LocalDate toDate) {
        return budgetEntryRepository.findRecurringBetween(fromDate, toDate);
    }

}
// Low-Code END
