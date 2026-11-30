package com.bervan.investtrack.service;

import com.bervan.investtrack.model.Wallet;
import com.bervan.logging.JsonLogger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

@Component
public class WalletAutoSnapshotScheduler {
    private static final ZoneId SCHEDULE_ZONE = ZoneId.of("Europe/Warsaw");
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");
    private final WalletRepository walletRepository;
    private final WalletAutoSnapshotService autoSnapshotService;

    public WalletAutoSnapshotScheduler(WalletRepository walletRepository,
                                       WalletAutoSnapshotService autoSnapshotService) {
        this.walletRepository = walletRepository;
        this.autoSnapshotService = autoSnapshotService;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Europe/Warsaw")
    public void createDueSnapshots() {
        LocalDate today = LocalDate.now(SCHEDULE_ZONE);
        for (Wallet wallet : walletRepository.findByEnableAutoSnapshotTrue()) {
            try {
                int created = autoSnapshotService.createDueSnapshots(wallet.getId(), today);
                if (created > 0) {
                    log.info("Created {} automatic snapshots for wallet {}", created, wallet.getId());
                }
            } catch (Exception e) {
                log.error("Failed to create automatic snapshots for wallet {}: {}", wallet.getId(), e.getMessage(), e);
            }
        }
    }
}
