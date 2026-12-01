package com.bervan.budget.entry;

import com.bervan.common.user.User;
import com.bervan.common.user.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Temporary, idempotent migration. Remove after it has run against every persistent database.
 */
@Component
public class BudgetEntryOwnerBackfill implements ApplicationRunner {
    private final BudgetEntryRepository budgetEntryRepository;
    private final UserRepository userRepository;

    public BudgetEntryOwnerBackfill(BudgetEntryRepository budgetEntryRepository, UserRepository userRepository) {
        this.budgetEntryRepository = budgetEntryRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<BudgetEntry> ownerlessEntries = budgetEntryRepository.findAllWithoutOwners();
        if (ownerlessEntries.isEmpty()) return;

        User owner = userRepository.findByUsername("zbyszek")
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot backfill ownerless budget entries: user 'zbyszek' does not exist."));

        ownerlessEntries.forEach(entry -> entry.addOwner(owner));
        budgetEntryRepository.saveAll(ownerlessEntries);
    }
}
