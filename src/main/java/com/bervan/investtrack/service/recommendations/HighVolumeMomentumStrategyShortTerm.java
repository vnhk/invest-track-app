package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service("High Volume Momentum Strategy")
public class HighVolumeMomentumStrategyShortTerm extends RankedMorningStrategy {
    public HighVolumeMomentumStrategyShortTerm(FileDiskStorageService files) {
        super(files);
    }

    @Override
    protected void select(ReportData report, LocalDate day, List<StockPriceData> morning) {
        split(report, topGainers(morning, Comparator.comparing(StockPriceData::getTransactions)));
    }
}
