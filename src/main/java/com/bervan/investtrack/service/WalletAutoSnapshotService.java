package com.bervan.investtrack.service;

import com.bervan.investtrack.api.AutoSnapshotRulesRequest;
import com.bervan.investtrack.api.WalletAutoSnapshotPreviewDto;
import com.bervan.investtrack.model.Wallet;
import com.bervan.investtrack.model.WalletSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

@Service
public class WalletAutoSnapshotService {
    private final WalletRepository walletRepository;
    private final WalletSnapshotRepository snapshotRepository;
    private final WalletAutoSnapshotRuleEvaluator ruleEvaluator = new WalletAutoSnapshotRuleEvaluator();

    public WalletAutoSnapshotService(WalletRepository walletRepository,
                                    WalletSnapshotRepository snapshotRepository) {
        this.walletRepository = walletRepository;
        this.snapshotRepository = snapshotRepository;
    }

    @Transactional
    public int createDueSnapshots(UUID walletId, LocalDate today) {
        Wallet wallet = walletRepository.findByIdForAutoSnapshot(walletId).orElse(null);
        if (wallet == null || Boolean.TRUE.equals(wallet.isDeleted()) || wallet.getOwners().isEmpty()
                || !Boolean.TRUE.equals(wallet.getEnableAutoSnapshot())
                || !hasValidSchedule(wallet)) {
            return 0;
        }

        LocalDate startDate = wallet.getAutoSnapshotStartDate();
        LocalDate endDate = wallet.getAutoSnapshotEndDate();
        int configuredDay = wallet.getAutoSnapshotDayOfMonth();
        if (today.isBefore(startDate)) return 0;

        YearMonth month = YearMonth.from(startDate);
        if (snapshotDate(month, configuredDay).isBefore(startDate)) month = month.plusMonths(1);

        int created = 0;
        YearMonth currentMonth = YearMonth.from(today);
        while (!month.isAfter(currentMonth)) {
            LocalDate dueDate = snapshotDate(month, configuredDay);
            if (endDate != null && dueDate.isAfter(endDate)) break;
            if (!dueDate.isAfter(today) && createSnapshotForDate(wallet, dueDate)) created++;
            month = month.plusMonths(1);
        }
        return created;
    }

    static LocalDate snapshotDate(YearMonth month, int configuredDay) {
        return month.atDay(Math.min(configuredDay, month.lengthOfMonth()));
    }

    public WalletAutoSnapshotRuleEvaluator.Evaluation validateRules(AutoSnapshotRulesRequest rules,
                                                                     WalletSnapshot previousSnapshot) {
        return ruleEvaluator.evaluate(rules, previousSnapshot);
    }

    public Optional<WalletAutoSnapshotPreviewDto> preview(Wallet wallet, LocalDate today) {
        if (!Boolean.TRUE.equals(wallet.getEnableAutoSnapshot()) || !hasValidSchedule(wallet)) return Optional.empty();
        LocalDate dueDate = nextDueDate(wallet.getId(), wallet.getAutoSnapshotStartDate(),
                wallet.getAutoSnapshotDayOfMonth(), wallet.getAutoSnapshotEndDate(), today);
        if (dueDate == null) return Optional.empty();
        WalletSnapshot previous = snapshotRepository
                .findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(wallet.getId(), dueDate)
                .orElse(null);
        if (previous == null) return Optional.empty();
        WalletAutoSnapshotRuleEvaluator.Evaluation result = ruleEvaluator.evaluate(rulesFromWallet(wallet), previous);
        if (!result.isValid()) return Optional.empty();
        return Optional.of(toPreview(dueDate, result));
    }

    public WalletAutoSnapshotRuleEvaluator.Evaluation validateForWallet(Wallet wallet, AutoSnapshotRulesRequest rules) {
        LocalDate dueDate = rules != null && Boolean.TRUE.equals(rules.getEnabled())
                ? nextDueDate(wallet.getId(), rules.getStartDate(), rules.getDayOfMonth(), rules.getEndDate(), LocalDate.now())
                : null;
        WalletSnapshot previous = dueDate == null
                ? snapshotRepository.findFirstByWallet_IdOrderBySnapshotDateDesc(wallet.getId()).orElse(null)
                : snapshotRepository.findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(wallet.getId(), dueDate).orElse(null);
        return ruleEvaluator.evaluate(rules, previous);
    }

    public AutoSnapshotRulesRequest rulesFromWallet(Wallet wallet) {
        AutoSnapshotRulesRequest rules = new AutoSnapshotRulesRequest();
        rules.setPortfolioValue(wallet.getAutoSnapshotPortfolioValueRule());
        rules.setEarnings(wallet.getAutoSnapshotEarningsRule());
        rules.setDeposit(wallet.getAutoSnapshotDepositRule());
        rules.setWithdrawal(wallet.getAutoSnapshotWithdrawalRule());
        rules.setNotes(wallet.getAutoSnapshotNotesRule());
        rules.setEnabled(wallet.getEnableAutoSnapshot());
        rules.setStartDate(wallet.getAutoSnapshotStartDate());
        rules.setDayOfMonth(wallet.getAutoSnapshotDayOfMonth());
        rules.setEndDate(wallet.getAutoSnapshotEndDate());
        return rules;
    }

    private boolean createSnapshotForDate(Wallet wallet, LocalDate dueDate) {
        UUID walletId = wallet.getId();
        if (snapshotRepository.findByWallet_IdAndSnapshotDate(walletId, dueDate).isPresent()) return false;

        WalletSnapshot previous = snapshotRepository
                .findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(walletId, dueDate)
                .orElse(null);
        if (previous == null || previous.getPortfolioValue() == null) return false;

        WalletAutoSnapshotRuleEvaluator.Evaluation result = ruleEvaluator.evaluate(rulesFromWallet(wallet), previous);
        if (!result.isValid()) {
            throw new IllegalStateException("Automatic snapshot rules could not be evaluated: " + result.errors());
        }
        WalletSnapshot snapshot = new WalletSnapshot();
        snapshot.setId(UUID.randomUUID());
        snapshot.setWallet(wallet);
        snapshot.setSnapshotDate(dueDate);
        snapshot.setPortfolioValue(result.values().get("portfolioValue"));
        snapshot.setMonthlyDeposit(result.values().get("deposit"));
        snapshot.setMonthlyWithdrawal(result.values().get("withdrawal"));
        snapshot.setMonthlyEarnings(result.values().get("earnings"));
        snapshot.setNotes(result.notes());
        snapshot.setDeleted(false);
        wallet.getOwners().forEach(snapshot::addOwner);
        snapshotRepository.save(snapshot);
        return true;
    }

    private boolean hasValidSchedule(Wallet wallet) {
        Integer day = wallet.getAutoSnapshotDayOfMonth();
        return wallet.getAutoSnapshotStartDate() != null
                && day != null && day >= 1 && day <= 31
                && (wallet.getAutoSnapshotEndDate() == null
                    || !wallet.getAutoSnapshotEndDate().isBefore(wallet.getAutoSnapshotStartDate()));
    }

    private LocalDate nextDueDate(UUID walletId, LocalDate startDate, Integer configuredDay,
                                  LocalDate endDate, LocalDate today) {
        if (startDate == null || configuredDay == null || configuredDay < 1 || configuredDay > 31) return null;
        YearMonth month = YearMonth.from(startDate);
        LocalDate dueDate = snapshotDate(month, configuredDay);
        if (dueDate.isBefore(startDate)) {
            month = month.plusMonths(1);
            dueDate = snapshotDate(month, configuredDay);
        }
        while (dueDate.isBefore(today)) {
            month = month.plusMonths(1);
            dueDate = snapshotDate(month, configuredDay);
        }
        if (endDate != null && dueDate.isAfter(endDate)) return null;
        for (int attempts = 0; attempts < 1200; attempts++) {
            if (snapshotRepository.findByWallet_IdAndSnapshotDate(walletId, dueDate).isEmpty()) return dueDate;
            month = month.plusMonths(1);
            dueDate = snapshotDate(month, configuredDay);
            if (endDate != null && dueDate.isAfter(endDate)) return null;
        }
        return null;
    }

    private WalletAutoSnapshotPreviewDto toPreview(LocalDate dueDate,
                                                    WalletAutoSnapshotRuleEvaluator.Evaluation result) {
        return new WalletAutoSnapshotPreviewDto(dueDate, result.values().get("portfolioValue"),
                result.values().get("deposit"), result.values().get("withdrawal"),
                result.values().get("earnings"), result.notes());
    }
}
