package com.bervan.budget.entry;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SearchOperation;
import com.bervan.common.search.model.SortDirection;
import com.bervan.common.service.BaseService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

// Low-Code START
@Service
public class BudgetEntryService extends BaseService<UUID, BudgetEntry> {

    private final BudgetEntryRepository budgetEntryRepository;

    public BudgetEntryService(BudgetEntryRepository repository, SearchService searchService) {
        super(repository, searchService);
        this.budgetEntryRepository = repository;
    }

    public List<BudgetEntry> loadRecurringBetween(LocalDate fromDate, LocalDate toDate) {
        return budgetEntryRepository.findRecurringBetween(fromDate, toDate);
    }

    public List<BudgetEntry> loadBetween(LocalDate start, LocalDate end, int limit, SortDirection direction) {
        SearchRequest request = new SearchRequest();
        request.addCriterion("DATE_FROM", BudgetEntry.class, "entryDate", SearchOperation.GREATER_EQUAL_OPERATION, start);
        request.addCriterion("DATE_TO", BudgetEntry.class, "entryDate", SearchOperation.LESS_EQUAL_OPERATION, end);
        return load(request, Pageable.ofSize(limit), "entryDate", direction);
    }

    public List<String> availableCategories() {
        return load(Pageable.ofSize(Integer.MAX_VALUE)).stream().map(BudgetEntry::getCategory)
                .filter(Objects::nonNull).distinct().sorted().toList();
    }

    public List<BudgetEntryTag> availableTags() {
        return tagsOf(load(Pageable.ofSize(Integer.MAX_VALUE))).sorted().toList();
    }

    public void replaceTags(Set<BudgetEntryTag> target, String input) {
        target.clear();
        if (input == null || input.isBlank()) return;
        List<String> names = Arrays.stream(input.split(",")).map(String::trim).filter(name -> !name.isBlank()).toList();
        if (names.isEmpty()) return;

        // Resolve names against the same owner-scoped entries for the whole request.
        Set<BudgetEntry> visible = load(Pageable.ofSize(Integer.MAX_VALUE));
        for (String name : names) {
            BudgetEntryTag tag = tagsOf(visible).filter(item -> name.equals(item.getName())).findFirst()
                    .orElseGet(() -> {
                        BudgetEntryTag created = new BudgetEntryTag();
                        created.setName(name);
                        return created;
                    });
            target.add(tag);
        }
    }

    private Stream<BudgetEntryTag> tagsOf(Set<BudgetEntry> entries) {
        return entries.stream().map(BudgetEntry::getTags).filter(Objects::nonNull)
                .flatMap(Collection::stream).filter(Objects::nonNull);
    }
}
// Low-Code END
