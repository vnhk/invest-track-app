package com.bervan.investtrack.api;

import java.math.BigDecimal;
import java.util.Map;

public record AutoSnapshotValidationResponse(
        boolean valid,
        Map<String, String> errors,
        Map<String, BigDecimal> calculatedValues,
        String notes) {
}
