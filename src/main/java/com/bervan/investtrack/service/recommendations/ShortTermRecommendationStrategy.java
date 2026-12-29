package com.bervan.investtrack.service.recommendations;

import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import com.bervan.logging.BaseProcessContext;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

public interface ShortTermRecommendationStrategy {

    ReportData loadReportData(LocalDate day, BaseProcessContext recommendationContext);

    default List<StockPriceData> getGoodComparedToMorning(List<StockPriceData> rec,
                                                          List<StockPriceData> evening,
                                                          Map<String, BigDecimal> morningMap) {
        return comparedToMorning(rec, evening, morningMap, 1);
    }

    default List<StockPriceData> getBadComparedToMorning(List<StockPriceData> rec,
                                                         List<StockPriceData> evening,
                                                         Map<String, BigDecimal> morningMap) {
        return comparedToMorning(rec, evening, morningMap, -1);
    }

    private List<StockPriceData> comparedToMorning(List<StockPriceData> rec, List<StockPriceData> evening,
                                                   Map<String, BigDecimal> morningMap, int direction) {
        return rec.stream()
                .map(r -> evening.stream()
                        .filter(e -> e.getSymbol() != null && e.getSymbol().equals(r.getSymbol()))
                        .findFirst()
                        .orElse(null))
                .filter(Objects::nonNull)
                .filter(e -> {
                    BigDecimal morningValue = morningMap.get(e.getSymbol());
                    if (morningValue == null || e.getChangePercent() == null) return false;
                    return e.getChangePercent().compareTo(morningValue) == direction;
                })
                .toList();
    }

    default String fileName(LocalDate day, String part) {
        return "STOCKS_PL_%02d_%02d_%s.xlsx".formatted(day.getDayOfMonth(), day.getMonthValue(), part);
    }

    default BigDecimal probability(List<?> good, List<?> bad) {
        int g = good == null ? 0 : good.size();
        int b = bad == null ? 0 : bad.size();
        int t = g + b;

        return t == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(g)
                .divide(BigDecimal.valueOf(t), 2, RoundingMode.HALF_UP);
    }

    default List<?> concatGood(ReportData r) {
        return Stream.of(
                        r.getGoodInvestmentsBasedOnBestRecommendation(),
                        r.getGoodInvestmentsBasedOnGoodRecommendation(),
                        r.getGoodInvestmentsBasedOnRiskyRecommendation())
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .toList();
    }

    default List<?> concatBad(ReportData r) {
        return Stream.of(
                        r.getBadInvestmentsBasedOnBestRecommendation(),
                        r.getBadInvestmentsBasedOnGoodRecommendation(),
                        r.getBadInvestmentsBasedOnRiskyRecommendation())
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .toList();
    }

}
