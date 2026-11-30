package com.bervan.investtrack.service;

import com.bervan.investtrack.model.Wallet;
import com.bervan.investtrack.model.WalletSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

@Service
public class WalletAutoSnapshotService {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final int MONEY_SCALE = 2;

    private final WalletRepository walletRepository;
    private final WalletSnapshotRepository snapshotRepository;

    public WalletAutoSnapshotService(WalletRepository walletRepository,
                                    WalletSnapshotRepository snapshotRepository) {
        this.walletRepository = walletRepository;
        this.snapshotRepository = snapshotRepository;
    }

    @Transactional
    public int createDueSnapshots(UUID walletId, LocalDate today) {
        Wallet wallet = walletRepository.findByIdForAutoSnapshot(walletId).orElse(null);
        if (wallet == null || !Boolean.TRUE.equals(wallet.getEnableAutoSnapshot())
                || !hasValidSchedule(wallet)) {
            return 0;
        }

        LocalDate startDate = wallet.getAutoSnapshotStartDate();
        LocalDate endDate = wallet.getAutoSnapshotEndDate();
        int configuredDay = wallet.getAutoSnapshotDayOfMonth();
        BigDecimal ratePercent = wallet.getAutoSnapshotRatePercent();
        if (today.isBefore(startDate)) return 0;

        YearMonth month = YearMonth.from(startDate);
        if (snapshotDate(month, configuredDay).isBefore(startDate)) month = month.plusMonths(1);

        int created = 0;
        YearMonth currentMonth = YearMonth.from(today);
        while (!month.isAfter(currentMonth)) {
            LocalDate dueDate = snapshotDate(month, configuredDay);
            if (endDate != null && dueDate.isAfter(endDate)) break;
            if (!dueDate.isAfter(today) && createSnapshotForDate(wallet, dueDate, ratePercent)) created++;
            month = month.plusMonths(1);
        }
        return created;
    }

    static LocalDate snapshotDate(YearMonth month, int configuredDay) {
        return month.atDay(Math.min(configuredDay, month.lengthOfMonth()));
    }

    private boolean createSnapshotForDate(Wallet wallet, LocalDate dueDate, BigDecimal ratePercent) {
        UUID walletId = wallet.getId();
        if (snapshotRepository.findByWallet_IdAndSnapshotDate(walletId, dueDate).isPresent()) return false;

        WalletSnapshot previous = snapshotRepository
                .findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(walletId, dueDate)
                .orElse(null);
        if (previous == null || previous.getPortfolioValue() == null) return false;

        BigDecimal earnings = previous.getPortfolioValue()
                .multiply(ratePercent)
                .divide(ONE_HUNDRED, MONEY_SCALE, RoundingMode.HALF_UP);
        WalletSnapshot snapshot = new WalletSnapshot();
        snapshot.setId(UUID.randomUUID());
        snapshot.setWallet(wallet);
        snapshot.setSnapshotDate(dueDate);
        snapshot.setPortfolioValue(previous.getPortfolioValue().add(earnings).setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        snapshot.setMonthlyDeposit(BigDecimal.ZERO.setScale(MONEY_SCALE));
        snapshot.setMonthlyWithdrawal(BigDecimal.ZERO.setScale(MONEY_SCALE));
        snapshot.setMonthlyEarnings(earnings);
        snapshot.setNotes("Automatic monthly snapshot at " + ratePercent.stripTrailingZeros().toPlainString() + "%");
        snapshot.setDeleted(false);
        wallet.getOwners().forEach(snapshot::addOwner);
        snapshotRepository.save(snapshot);
        return true;
    }

    private boolean hasValidSchedule(Wallet wallet) {
        Integer day = wallet.getAutoSnapshotDayOfMonth();
        BigDecimal rate = wallet.getAutoSnapshotRatePercent();
        return wallet.getAutoSnapshotStartDate() != null
                && day != null && day >= 1 && day <= 31
                && rate != null && rate.compareTo(new BigDecimal("0.01")) >= 0
                && rate.compareTo(ONE_HUNDRED) <= 0
                && (wallet.getAutoSnapshotEndDate() == null
                    || !wallet.getAutoSnapshotEndDate().isBefore(wallet.getAutoSnapshotStartDate()));
    }
}
