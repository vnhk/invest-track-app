package com.bervan.investtrack.model;

import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.model.PersistableTableOwnedData;
import com.bervan.core.model.BaseModel;
import com.bervan.ieentities.ExcelIEEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Where;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Inheritance(strategy = InheritanceType.TABLE_PER_CLASS)
@Getter
@Setter
@Where(clause = "deleted = false or deleted is null")
public class Wallet extends BervanOwnedBaseEntity<UUID> implements PersistableTableOwnedData<UUID>, ExcelIEEntity<UUID>, BaseModel<UUID> {
    @Id
    private UUID id;

    private String name;
    private String description;
    private String currency;
    private String riskLevel;
    private LocalDateTime createdDate;
    private Boolean compareWithSP500; // null treated as true (opt-out model)

    private Boolean enableAutoSnapshot = false;
    private LocalDate autoSnapshotStartDate;
    private Integer autoSnapshotDayOfMonth;
    private LocalDate autoSnapshotEndDate;
    @Column(precision = 7, scale = 4)
    private BigDecimal autoSnapshotRatePercent;
    @Column(length = 2000)
    private String autoSnapshotPortfolioValueRule;
    @Column(length = 2000)
    private String autoSnapshotEarningsRule;
    @Column(length = 2000)
    private String autoSnapshotDepositRule;
    @Column(length = 2000)
    private String autoSnapshotWithdrawalRule;
    @Column(length = 2000)
    private String autoSnapshotNotesRule;

    private String walletType = WalletType.INVESTMENT.name();

    @OneToMany(mappedBy = "wallet", cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
    @OrderBy("snapshotDate ASC")
    @Where(clause = "deleted = false or deleted is null")
    private List<WalletSnapshot> snapshots = new ArrayList<>();

    private LocalDateTime modificationDate;
    private boolean deleted;

    public Wallet() {
        this.createdDate = LocalDateTime.now();
    }

    public Wallet(String name, String description, String currency) {
        this();
        this.name = name;
        this.description = description;
        this.currency = currency;
    }

    // Calculate fields dynamically from snapshots
    @Transient
    public BigDecimal getInitialValue() {
        if (snapshots.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return snapshots.stream()
                .min((s1, s2) -> s1.getSnapshotDate().compareTo(s2.getSnapshotDate()))
                .map(WalletSnapshot::getPortfolioValue)
                .orElse(BigDecimal.ZERO);
    }

    @Transient
    public BigDecimal getCurrentValue() {
        if (snapshots.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return snapshots.stream()
                .max((s1, s2) -> s1.getSnapshotDate().compareTo(s2.getSnapshotDate()))
                .map(WalletSnapshot::getPortfolioValue)
                .orElse(BigDecimal.ZERO);
    }

    @Transient
    public BigDecimal getTotalDeposits() {
        return snapshots.stream()
                .map(WalletSnapshot::getMonthlyDeposit)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .subtract(getTotalWithdrawals());
    }

    @Transient
    public BigDecimal getTotalWithdrawals() {
        return snapshots.stream()
                .map(WalletSnapshot::getMonthlyWithdrawal)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transient
    public BigDecimal getTotalEarnings() {
        return snapshots.stream()
                .map(WalletSnapshot::getMonthlyEarnings)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transient
    public BigDecimal getReturnRate() {
        BigDecimal netInvestment = calculateNetInvestment();
        if (netInvestment.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal totalReturn = calculateTotalReturn();
            return totalReturn.divide(netInvestment, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        } else {
            return BigDecimal.ZERO;
        }
    }

    public BigDecimal calculateTotalReturn() {
        return getCurrentValue().subtract(calculateNetInvestment());
    }

    public BigDecimal calculateNetInvestment() {
        return getTotalDeposits();
    }

    public boolean isInvestmentLike() {
        if (walletType == null) return true;
        try {
            return WalletType.valueOf(walletType).isInvestmentLike();
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public boolean isPPK() {
        if (walletType == null) return true;
        try {
            return WalletType.valueOf(walletType) == WalletType.PPK;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public boolean isInvestmentFund() {
        if (walletType == null) return true;
        try {
            return WalletType.valueOf(walletType) == WalletType.INVESTMENT_FUND;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public String getTableFilterableColumnValue() {
        return name;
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
    public Boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(Boolean deleted) {
        this.deleted = deleted;
    }
}
