package com.bervan.investtrack.api;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.budget.entry.BudgetEntryService;
import com.bervan.core.model.DefaultCustomMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BudgetTagDtoToModelMapper implements DefaultCustomMapper<String, Set<BudgetEntryTag>> {

    private final BudgetEntryService budgetEntryService;

    @Override
    public Set<BudgetEntryTag> map(String obj, Field fromField, Field toField) {
        Set<BudgetEntryTag> tags = new HashSet<>();
        budgetEntryService.replaceTags(tags, obj);
        return tags;
    }

    @Override
    public Class<String> getFrom() {
        return String.class;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<Set<BudgetEntryTag>> getTo() {
        return (Class<Set<BudgetEntryTag>>) (Class<?>) Set.class;
    }
}
