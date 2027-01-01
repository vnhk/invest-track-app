package com.bervan.investtrack.service;

import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.model.WalletSnapshot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WalletSnapshotRepository extends BaseRepository<WalletSnapshot, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<WalletSnapshot> findAllByWallet_Id(UUID walletId);

    Optional<WalletSnapshot> findByWallet_IdAndSnapshotDate(UUID walletId, LocalDate snapshotDate);

    Optional<WalletSnapshot> findFirstByWallet_IdAndSnapshotDateLessThanOrderBySnapshotDateDesc(
            UUID walletId, LocalDate snapshotDate);

    Optional<WalletSnapshot> findFirstByWallet_IdOrderBySnapshotDateDesc(UUID walletId);

}
