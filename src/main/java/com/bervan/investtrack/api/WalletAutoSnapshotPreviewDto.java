package com.bervan.investtrack.api;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WalletAutoSnapshotPreviewDto(
        LocalDate snapshotDate,
        BigDecimal portfolioValue,
        BigDecimal monthlyDeposit,
        BigDecimal monthlyWithdrawal,
        BigDecimal monthlyEarnings,
        String notes) {
}
