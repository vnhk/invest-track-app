package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.config.ViewAutoConfigLoader;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WalletAutoSnapshotConfigTest {
    @Test
    void loadsDecimalRateBoundsFromWalletYamlAndValidatesThem() throws Exception {
        EntityConfigValidator validator = new EntityConfigValidator(
                new ViewAutoConfigLoader(List.of()).viewAutoConfig());

        assertTrue(validator.validate("Wallet", Map.of("autoSnapshotRatePercent", new BigDecimal("0.01"))).isEmpty());
        assertTrue(validator.validate("Wallet", Map.of("autoSnapshotRatePercent", new BigDecimal("100"))).isEmpty());
        assertFalse(validator.validate("Wallet", Map.of("autoSnapshotRatePercent", new BigDecimal("0.009"))).isEmpty());
        assertFalse(validator.validate("Wallet", Map.of("autoSnapshotRatePercent", new BigDecimal("100.01"))).isEmpty());
        assertFalse(validator.validate("Wallet", Map.of("autoSnapshotDayOfMonth", 0)).isEmpty());
        assertFalse(validator.validate("Wallet", Map.of("autoSnapshotDayOfMonth", 32)).isEmpty());
    }
}
