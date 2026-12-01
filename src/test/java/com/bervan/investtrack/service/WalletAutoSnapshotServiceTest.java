package com.bervan.investtrack.service;

import com.bervan.common.user.User;
import com.bervan.investtrack.model.Wallet;
import com.bervan.investtrack.model.WalletSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WalletAutoSnapshotServiceTest {
    private Wallet wallet;
    private WalletRepository walletRepository;
    private WalletSnapshotRepository snapshotRepository;
    private WalletAutoSnapshotService service;
    private List<WalletSnapshot> storedSnapshots;

    @BeforeEach
    void setUp() {
        wallet = new Wallet();
        wallet.setId(UUID.randomUUID());
        wallet.setEnableAutoSnapshot(true);
        wallet.setAutoSnapshotStartDate(LocalDate.of(2026, 1, 1));
        wallet.setAutoSnapshotDayOfMonth(31);
        wallet.setAutoSnapshotEarningsRule("${prevPortfolioValue}*0.1");
        wallet.setAutoSnapshotPortfolioValueRule("${prevPortfolioValue}+${earnings}");
        User owner = new User();
        owner.setId(UUID.randomUUID());
        wallet.addOwner(owner);

        walletRepository = mock(WalletRepository.class);
        snapshotRepository = mock(WalletSnapshotRepository.class);
        storedSnapshots = new ArrayList<>();
        when(walletRepository.findByIdForAutoSnapshot(wallet.getId())).thenReturn(Optional.of(wallet));
        when(snapshotRepository.findByWallet_IdAndSnapshotDate(any(), any())).thenAnswer(invocation ->
                storedSnapshots.stream()
                        .filter(snapshot -> snapshot.getSnapshotDate().equals(invocation.getArgument(1)))
                        .findFirst());
        when(snapshotRepository.findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(any(), any()))
                .thenAnswer(invocation -> storedSnapshots.stream()
                        .filter(snapshot -> snapshot.getSnapshotDate().isBefore(invocation.getArgument(1)))
                        .max((left, right) -> left.getSnapshotDate().compareTo(right.getSnapshotDate())));
        when(snapshotRepository.save(any(WalletSnapshot.class))).thenAnswer(invocation -> {
            WalletSnapshot snapshot = invocation.getArgument(0);
            storedSnapshots.add(snapshot);
            return snapshot;
        });
        service = new WalletAutoSnapshotService(walletRepository, snapshotRepository);
    }

    @Test
    void compoundsMonthlyAndClipsDayToLastDayOfShortMonthsWithoutDuplicatingOnRetry() {
        WalletSnapshot opening = snapshot(LocalDate.of(2025, 12, 31), "1000.00");
        storedSnapshots.add(opening);

        assertEquals(3, service.createDueSnapshots(wallet.getId(), LocalDate.of(2026, 3, 31)));

        assertEquals(List.of(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
                storedSnapshots.subList(1, 4).stream().map(WalletSnapshot::getSnapshotDate).toList());
        assertEquals(new BigDecimal("1100.00"), storedSnapshots.get(1).getPortfolioValue());
        assertEquals(new BigDecimal("1210.00"), storedSnapshots.get(2).getPortfolioValue());
        assertEquals(new BigDecimal("1331.00"), storedSnapshots.get(3).getPortfolioValue());
        assertEquals(new BigDecimal("100.00"), storedSnapshots.get(1).getMonthlyEarnings());
        assertEquals(new BigDecimal("110.00"), storedSnapshots.get(2).getMonthlyEarnings());
        assertEquals(new BigDecimal("121.00"), storedSnapshots.get(3).getMonthlyEarnings());
        assertEquals(new BigDecimal("0.00"), storedSnapshots.get(1).getMonthlyDeposit());
        assertEquals(1, storedSnapshots.get(1).getOwners().size());

        assertEquals(0, service.createDueSnapshots(wallet.getId(), LocalDate.of(2026, 3, 31)));
        assertEquals(4, storedSnapshots.size());
    }

    @Test
    void respectsStartAndOptionalEndDatesAndWaitsForAnOpeningSnapshot() {
        wallet.setAutoSnapshotStartDate(LocalDate.of(2026, 1, 20));
        wallet.setAutoSnapshotDayOfMonth(15);
        wallet.setAutoSnapshotEndDate(LocalDate.of(2026, 2, 28));

        assertEquals(0, service.createDueSnapshots(wallet.getId(), LocalDate.of(2026, 2, 28)));
        storedSnapshots.add(snapshot(LocalDate.of(2026, 1, 20), "500.00"));
        assertEquals(1, service.createDueSnapshots(wallet.getId(), LocalDate.of(2026, 2, 28)));
        assertEquals(LocalDate.of(2026, 2, 15), storedSnapshots.get(1).getSnapshotDate());
        assertEquals(0, service.createDueSnapshots(wallet.getId(), LocalDate.of(2026, 3, 31)));
    }

    @Test
    void clipsThirtyFirstToLeapDayInLeapYears() {
        assertEquals(LocalDate.of(2028, 2, 29),
                WalletAutoSnapshotService.snapshotDate(YearMonth.of(2028, 2), 31));
    }

    private WalletSnapshot snapshot(LocalDate date, String value) {
        WalletSnapshot snapshot = new WalletSnapshot();
        snapshot.setId(UUID.randomUUID());
        snapshot.setWallet(wallet);
        snapshot.setSnapshotDate(date);
        snapshot.setPortfolioValue(new BigDecimal(value));
        snapshot.setMonthlyDeposit(BigDecimal.ZERO);
        snapshot.setMonthlyWithdrawal(BigDecimal.ZERO);
        snapshot.setMonthlyEarnings(BigDecimal.ZERO);
        return snapshot;
    }
}
