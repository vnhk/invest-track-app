package com.bervan.budget.entry;

import com.bervan.history.model.BaseRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;

import java.util.UUID;

// Low-Code START
@Repository
public interface BudgetEntryRepository extends BaseRepository<BudgetEntry, UUID> {

    @Query("select e from BudgetEntry e where e.owners is empty")
    java.util.List<BudgetEntry> findAllWithoutOwners();

    @Query("select e from BudgetEntry e where e.isRecurring = true and e.entryDate between :fromDate and :toDate and (e.deleted = false or e.deleted is null)")
    List<BudgetEntry> findRecurringBetween(@Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from BudgetEntry e where e.id = :id")
    java.util.Optional<BudgetEntry> findByIdForUpdate(@Param("id") UUID id);

}
// Low-Code END
