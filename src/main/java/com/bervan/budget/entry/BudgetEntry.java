package com.bervan.budget.entry;

import com.bervan.budget.BudgetEntryTag;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.model.PersistableTableOwnedData;
import com.bervan.core.model.BaseModel;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// Low-Code START
@Entity
@Getter
@Setter
@Inheritance(strategy = InheritanceType.TABLE_PER_CLASS)
@AllArgsConstructor
public class BudgetEntry extends BervanOwnedBaseEntity<UUID> implements PersistableTableOwnedData<UUID>, BaseModel<UUID> {

    @Id
    private UUID id;
    private String name;
    private Boolean deleted = false;
    private LocalDateTime modificationDate;
    private String category;
    private String currency;
    private BigDecimal value;
    private LocalDate entryDate;
    private String paymentMethod;
    private String entryType;
    private String notes;
    private Boolean isRecurring;
    @OneToMany(mappedBy = "budgetEntry", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BudgetEntryAttachment> attachments = new ArrayList<>();
    @ManyToMany(fetch = FetchType.EAGER, cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinTable(
            name = "budget_entry_tags",
            joinColumns = @JoinColumn(name = "budget_entry_id"),
            inverseJoinColumns = @JoinColumn(name = "budget_tag_id")
    )
    private Set<BudgetEntryTag> tags = new HashSet<>();

    // Default constructor
    public BudgetEntry() {
        // constructor body
    }

    public BudgetEntry(String name) {
        this.name = name;
    }

    public BudgetEntry(UUID id, String name, Boolean deleted, LocalDateTime modificationDate,
                       String category, String currency, BigDecimal value, LocalDate entryDate,
                       String paymentMethod, String entryType, String notes, Boolean isRecurring,
                       Set<BudgetEntryTag> tags) {
        this.id = id;
        this.name = name;
        this.deleted = deleted;
        this.modificationDate = modificationDate;
        this.category = category;
        this.currency = currency;
        this.value = value;
        this.entryDate = entryDate;
        this.paymentMethod = paymentMethod;
        this.entryType = entryType;
        this.notes = notes;
        this.isRecurring = isRecurring;
        this.tags = tags == null ? new HashSet<>() : tags;
        this.attachments = new ArrayList<>();
    }

    @Override
    public Boolean isDeleted() {
        return deleted;
    }

    @Override
    public void setDeleted(Boolean value) {
        this.deleted = value;
    }

    @Override
    public LocalDateTime getModificationDate() {
        return modificationDate;
    }

    @Override
    public void setModificationDate(LocalDateTime modificationDate) {
        this.modificationDate = modificationDate;
    }

    @Override
    public String getTableFilterableColumnValue() {
        return id.toString();
    }
}
// Low-Code END
