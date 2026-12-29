package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service("Low Volatility Growers Strategy")
public class LowVolatilityGrowersStrategyShortTerm extends RankedMorningStrategy {
    private static final BigDecimal MIN_CHANGE = BigDecimal.valueOf(0.5);
    private static final BigDecimal MAX_CHANGE = BigDecimal.valueOf(2.0);

    public LowVolatilityGrowersStrategyShortTerm(FileDiskStorageService files) {
        super(files);
    }

    @Override
    protected void select(ReportData report, LocalDate day, List<StockPriceData> morning) {
        List<StockPriceData> candidates = morning.stream()
                .filter(d -> d.getSymbol() != null)
                .filter(d -> d.getChangePercent() != null)
                .filter(d -> d.getChangePercent().compareTo(MIN_CHANGE) >= 0)
                .filter(d -> d.getChangePercent().compareTo(MAX_CHANGE) <= 0)
                .filter(d -> d.getTransactions() != null && d.getTransactions() >= 20)
                .sorted(Comparator.comparing(StockPriceData::getChangePercent))
                .limit(10)
                .toList();
        split(report, candidates);
    }
}
