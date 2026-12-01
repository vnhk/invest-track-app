package com.bervan.investtrack.api;

import com.bervan.core.model.BaseDTO;
import com.bervan.core.model.BaseModel;
import com.bervan.investtrack.model.Wallet;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WalletCreateRequest implements BaseDTO<UUID> {
    private UUID id;
    private String name;
    private String description;
    private String currency;
    private String riskLevel;
    private String walletType;
    private Boolean compareWithSP500;
    private Boolean enableAutoSnapshot = false;
    private LocalDate autoSnapshotStartDate;
    private Integer autoSnapshotDayOfMonth;
    private LocalDate autoSnapshotEndDate;
    private BigDecimal autoSnapshotRatePercent;
    private String autoSnapshotPortfolioValueRule;
    private String autoSnapshotEarningsRule;
    private String autoSnapshotDepositRule;
    private String autoSnapshotWithdrawalRule;
    private String autoSnapshotNotesRule;

    @Override
    public Class<? extends BaseModel<UUID>> dtoTarget() {
        return Wallet.class;
    }
}
