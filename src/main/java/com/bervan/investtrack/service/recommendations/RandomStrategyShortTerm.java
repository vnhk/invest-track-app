package com.bervan.investtrack.service.recommendations;

import com.bervan.filestorage.service.FileDiskStorageService;
import com.bervan.investtrack.model.StockPriceData;
import com.bervan.investtrack.service.ReportData;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

@Service("Random Strategy")
public class RandomStrategyShortTerm extends RankedMorningStrategy {
    public RandomStrategyShortTerm(FileDiskStorageService files) {
        super(files);
    }

    @Override
    protected void select(ReportData report, LocalDate day, List<StockPriceData> morning) {
        List<StockPriceData> active = morning.stream()
                .filter(p -> p.getTransactions() != null && p.getTransactions() >= 10)
                .toList();
        List<StockPriceData> shuffled = new ArrayList<>(active.size() >= 10 ? active : morning);
        Collections.shuffle(shuffled, new Random(day.toEpochDay()));
        split(report, shuffled.subList(0, Math.min(10, shuffled.size())));
    }
}
