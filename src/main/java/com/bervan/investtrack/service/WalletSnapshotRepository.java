package com.bervan.investtrack.service;

import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.model.WalletSnapshot;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WalletSnapshotRepository extends BaseRepository<WalletSnapshot, UUID> {
    Optional<WalletSnapshot> findByWallet_IdAndSnapshotDate(UUID walletId, LocalDate snapshotDate);

    Optional<WalletSnapshot> findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(
            UUID walletId, LocalDate snapshotDate);

    Optional<WalletSnapshot> findFirstByWallet_IdOrderBySnapshotDateDesc(UUID walletId);

}
