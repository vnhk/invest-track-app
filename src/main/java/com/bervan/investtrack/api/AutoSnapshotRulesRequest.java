package com.bervan.investtrack.api;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class AutoSnapshotRulesRequest {
    private Boolean enabled;
    private LocalDate startDate;
    private Integer dayOfMonth;
    private LocalDate endDate;
    private String portfolioValue;
    private String earnings;
    private String deposit;
    private String withdrawal;
    private String notes;
}
