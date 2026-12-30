package com.bervan.investtrack.api;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.core.model.DefaultCustomMapper;
import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BudgetTagToDtoMapper implements DefaultCustomMapper<Set<BudgetEntryTag>, String> {

    @Override
    public String map(Set<BudgetEntryTag> obj, Field fromField, Field toField) {
        if (obj == null || obj.isEmpty()) return null;
        return obj.stream().map(BudgetEntryTag::getName)
                .filter(name -> name != null && !name.isBlank()).collect(Collectors.joining(","));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<Set<BudgetEntryTag>> getFrom() {
        return (Class<Set<BudgetEntryTag>>) (Class<?>) Set.class;
    }

    @Override
    public Class<String> getTo() {
        return String.class;
    }
}
