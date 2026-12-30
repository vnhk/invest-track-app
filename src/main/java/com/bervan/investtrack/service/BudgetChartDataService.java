package com.bervan.investtrack.service;

import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryService;
import com.bervan.common.search.model.SortDirection;
import com.bervan.investtrack.api.BudgetEntryDto;
import com.bervan.investtrack.api.MoneyFlowDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BudgetChartDataService {

    private static final DateTimeFormatter FLOW_DATE = DateTimeFormatter.ofPattern("MM-dd-yyyy");
    private final BudgetEntryService budgetEntryService;
    private final CurrencyConverter currencyConverter;

    public MoneyFlowDto moneyFlow(List<BudgetEntryDto> entries) {
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal bank = BigDecimal.ZERO;
        if (entries.isEmpty()) return new MoneyFlowDto(cash, bank, "", "");

        for (BudgetEntryDto entry : entries) {
            BigDecimal amount = entry.getValue();
            String currency = entry.getCurrency();
            if (!currency.equalsIgnoreCase("PLN")) {
                amount = currencyConverter.convert(amount, CurrencyConverter.Currency.of(currency), CurrencyConverter.Currency.PLN);
            }
            if (entry.getEntryType().equalsIgnoreCase("Expense")) amount = amount.negate();
            if (entry.getPaymentMethod().equalsIgnoreCase("Cash")) cash = cash.add(amount);
            else bank = bank.add(amount);
        }

        return new MoneyFlowDto(cash, bank, entries.get(0).getEntryDate().format(FLOW_DATE),
                entries.get(entries.size() - 1).getEntryDate().format(FLOW_DATE));
    }

    public MonthlyBudgetData getMonthlyIncomeExpense(LocalDate startDate, LocalDate endDate) {
        List<BudgetEntry> entries = budgetEntryService.loadBetween(startDate, endDate, 100_000, SortDirection.ASC);
        Map<String, BigDecimal> income = new LinkedHashMap<>();
        Map<String, BigDecimal> expense = new LinkedHashMap<>();
        YearMonth end = YearMonth.from(endDate);
        for (YearMonth month = YearMonth.from(startDate); !month.isAfter(end); month = month.plusMonths(1)) {
            String key = formatYearMonth(month);
            income.put(key, BigDecimal.ZERO);
            expense.put(key, BigDecimal.ZERO);
        }

        for (BudgetEntry entry : entries) {
            if (entry.getEntryDate() == null || entry.getValue() == null) continue;
            String key = formatYearMonth(YearMonth.from(entry.getEntryDate()));
            Map<String, BigDecimal> totals = "Income".equals(entry.getEntryType()) ? income : expense;
            totals.merge(key, entry.getValue().abs(), BigDecimal::add);
        }

        return new MonthlyBudgetData(income, expense);
    }

    private String formatYearMonth(YearMonth month) {
        return String.format("%d-%02d", month.getYear(), month.getMonthValue());
    }

    public record MonthlyBudgetData(Map<String, BigDecimal> income, Map<String, BigDecimal> expense) {}
}
