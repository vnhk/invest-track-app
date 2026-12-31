package com.bervan.budget;

import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryService;
import com.bervan.investtrack.service.CurrencyConverter;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BudgetGridService {

    private final BudgetEntryService budgetEntryService;
    private final CurrencyConverter currencyConverter;

    public BudgetGridService(BudgetEntryService budgetEntryService, CurrencyConverter currencyConverter) {
        this.budgetEntryService = budgetEntryService;
        this.currencyConverter = currencyConverter;
    }

    public List<BudgetEntry> loadAllRecurringLastMonth() {
        LocalDate now = LocalDate.now();
        LocalDate firstDayLastMonth = now.minusMonths(1).withDayOfMonth(1);
        LocalDate lastDayLastMonth = firstDayLastMonth.withDayOfMonth(firstDayLastMonth.lengthOfMonth());
        return budgetEntryService.loadRecurringBetween(firstDayLastMonth, lastDayLastMonth);
    }

    public BudgetEntry getCopyForNewDate(LocalDate newDate, BudgetEntry entry) {
        BudgetEntry newBudgetEntry = new BudgetEntry(null, entry.getName(), false, LocalDateTime.now(), entry.getCategory(),
                entry.getCurrency(), entry.getValue(), newDate, entry.getPaymentMethod(), entry.getEntryType(), entry.getNotes(), entry.getIsRecurring(), entry.getTags());
        entry.getOwners().forEach(newBudgetEntry::addOwner);
        return newBudgetEntry;
    }

    public void copyRecurringToAnotherDate(LocalDate newDate) {
        List<BudgetEntry> budgetEntries = loadAllRecurringLastMonth();
        for (BudgetEntry budgetEntry : budgetEntries) {
            if (budgetEntry.getOwners().isEmpty()) continue;
            BudgetEntry copyForNewDate = getCopyForNewDate(newDate, budgetEntry);
            budgetEntryService.save(copyForNewDate);
        }
    }

    public List<BudgetEntry> load(Set<UUID> uuids) {
        return budgetEntryService.loadById(uuids);
    }

    public void update(List<BudgetEntry> originalSelected, LocalDate newDate, String newCategory) {
        originalSelected.forEach(e -> {
            if (newDate != null) {
                e.setEntryDate(newDate);
            }
            if (newCategory != null && !newCategory.trim().isEmpty()) {
                e.setCategory(newCategory);
            }

        });
        budgetEntryService.save(originalSelected);
    }
}
