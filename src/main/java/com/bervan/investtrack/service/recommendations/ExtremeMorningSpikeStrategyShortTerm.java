package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service("Extreme Morning Spike Strategy")
public class ExtremeMorningSpikeStrategyShortTerm extends RankedMorningStrategy {
    public ExtremeMorningSpikeStrategyShortTerm(FileDiskStorageService files) {
        super(files);
    }

    @Override
    protected void select(ReportData report, LocalDate day, List<StockPriceData> morning) {
        var ranked = topGainers(morning, Comparator.comparing(StockPriceData::getChangePercent));
        selectMatchingMorningRows(report, ranked, morning);
    }
}
