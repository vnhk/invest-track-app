package com.bervan.investtrack.service;

import com.bervan.common.service.SystemUserExecutor;
import com.bervan.investtrack.model.Wallet;
import com.bervan.logging.JsonLogger;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

@Component
public class WalletAutoSnapshotScheduler {
    private static final ZoneId SCHEDULE_ZONE = ZoneId.of("Europe/Warsaw");
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "investments");
    private final WalletRepository walletRepository;
    private final WalletAutoSnapshotService autoSnapshotService;
    private final SystemUserExecutor systemUser;

    public WalletAutoSnapshotScheduler(WalletRepository walletRepository,
                                       WalletAutoSnapshotService autoSnapshotService,
                                       SystemUserExecutor systemUser) {
        this.walletRepository = walletRepository;
        this.autoSnapshotService = autoSnapshotService;
        this.systemUser = systemUser;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        try {
            log.info("Checking for missed automatic wallet snapshots at startup");
            createDueSnapshots();
        } catch (RuntimeException e) {
            log.error("Wallet snapshot startup check failed. The daily job will retry.", e);
        }
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Europe/Warsaw")
    public void createDueSnapshots() {
        systemUser.run(() -> processWallets(lastScheduledDate(LocalDateTime.now(SCHEDULE_ZONE))));
    }

    static LocalDate lastScheduledDate(LocalDateTime warsawTime) {
        LocalDate date = warsawTime.toLocalDate();
        return warsawTime.toLocalTime().isBefore(LocalTime.of(0, 5)) ? date.minusDays(1) : date;
    }

    private void processWallets(LocalDate through) {
        var wallets = walletRepository.findByEnableAutoSnapshotTrue();
        log.info("Checking automatic snapshots for {} wallets through {}", wallets.size(), through);
        for (Wallet wallet : wallets) {
            try {
                int created = autoSnapshotService.createDueSnapshots(wallet.getId(), through);
                if (created > 0) {
                    log.info("Created {} automatic snapshots for wallet {}", created, wallet.getId());
                }
            } catch (Exception e) {
                log.error("Failed to create automatic snapshots for wallet {}: {}", wallet.getId(), e.getMessage(), e);
            }
        }
    }
}
